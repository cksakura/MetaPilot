package uk.ac.quadram.metapilot.core.MGYG;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import uk.ac.quadram.metapilot.core.workflow.ProgressCallback;
import uk.ac.quadram.metapilot.task.mag.MagDbItem;
import uk.ac.quadram.metapilot.task.mag.MagDbItem.MagVersion;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Headless MGYG repository discovery/compare service (FTP listing only).
 *
 * A check lists catalogue and version folders only. Genome groups under
 * {@code species_catalogue} are not listed here; that walk is what makes EBI
 * FTP stall. A newer remote version is recorded on the saved catalogue, and
 * the saved species count, genome ids, repository, models, and peptide
 * libraries stay in place. The genome list is read when that version is downloaded.
 */
public final class MGYGRepositoryService {

    private static final String SERVER = "ftp.ebi.ac.uk";
    private static final int PORT = 21;
    private static final String USER = "anonymous";
    private static final String PASS = "";

    private static final String MGNIFY_ROOT = "/pub/databases/metagenomics/mgnify_genomes";
    private static final Pattern VERSION_NAME = Pattern.compile("v\\d+(?:\\.\\d+)*", Pattern.CASE_INSENSITIVE);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(30);
    /** EBI often takes longer than a minute to finish one directory listing. */
    private static final Duration LIST_TIMEOUT = Duration.ofMinutes(3);

    private MGYGRepositoryService() {
    }

    public static MagDbItem[] discoverRepositories(ProgressCallback cb) throws IOException {
        return refreshRepositories(null, cb);
    }

    /**
     * Compare remote latest versions against local configured items.
     * A matching saved version is returned unchanged. A newer remote version is
     * appended without listing genome groups and without dropping the saved fields.
     */
    public static MagDbItem[] compareRepositories(MagDbItem[] localItems, ProgressCallback cb) throws IOException {
        return refreshRepositories(localItems, cb);
    }

    static boolean isCatalogueVersionName(String name) {
        return name != null && VERSION_NAME.matcher(name).matches();
    }

    /** Positive when {@code left} is a newer catalogue version than {@code right}. */
    static int compareCatalogueVersions(String left, String right) {
        int[] a = versionNumbers(left);
        int[] b = versionNumbers(right);
        int n = Math.max(a.length, b.length);
        for (int i = 0; i < n; i++) {
            int av = i < a.length ? a[i] : 0;
            int bv = i < b.length ? b[i] : 0;
            if (av != bv) {
                return Integer.compare(av, bv);
            }
        }
        return 0;
    }

    /**
     * A saved catalogue matches when its current version name is the remote latest.
     * The species count is not required: genome groups are not listed during a check.
     */
    static boolean savedRecordMatchesRemote(MagDbItem local, String remoteVersion) {
        return local != null
                && remoteVersion != null
                && remoteVersion.equals(local.getCatalogueVersion());
    }

    /**
     * Record a remote version without listing its genome groups. An existing item
     * keeps its repository, models, peptide libraries, genome ids, and older versions.
     * The new version's species count stays 0 until that version is downloaded.
     */
    static MagDbItem noteRemoteVersion(MagDbItem local, String catalogueId, String version, Date date) {
        MagDbItem item = local != null ? local : new MagDbItem(catalogueId, "MGYG");
        if (version == null) {
            return item;
        }
        if (version.equals(item.getCatalogueVersion())) {
            return item;
        }
        for (MagVersion existing : item.getVersionList()) {
            if (version.equals(existing.getCatalogueVersion())) {
                return item;
            }
        }
        item.addVersion(version, 0, date != null ? date : new Date(), false);
        return item;
    }

    private static MagDbItem[] refreshRepositories(MagDbItem[] localItems, ProgressCallback cb) throws IOException {
        if (cb == null) cb = new ProgressCallback.NoOp();

        HashMap<String, MagDbItem> localByCatalogue = new HashMap<>();
        if (localItems != null) {
            for (MagDbItem li : localItems) {
                if (li != null && li.getCatalogueID() != null && !localByCatalogue.containsKey(li.getCatalogueID())) {
                    localByCatalogue.put(li.getCatalogueID(), li);
                }
            }
        }

        FtpSession ftp = new FtpSession(openClient());
        List<MagDbItem> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        try {
            cb.onMessage("Connecting to " + SERVER + " ...");
            ftp.connect();
            cb.onMessage("Connected.");

            FTPFile[] catalogues = ftp.listFiles(MGNIFY_ROOT, cb);
            if (catalogues == null) {
                catalogues = new FTPFile[0];
            }

            int total = 0;
            for (FTPFile cat : catalogues) {
                if (cat != null && cat.isDirectory() && isCatalogueName(cat.getName())) {
                    total++;
                }
            }
            int processed = 0;

            for (FTPFile cat : catalogues) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new IOException("Interrupted during repository discovery");
                }
                if (cat == null || !cat.isDirectory() || !isCatalogueName(cat.getName())) {
                    continue;
                }

                String catalogueId = cat.getName();
                String cataloguePath = MGNIFY_ROOT + "/" + catalogueId;
                processed++;
                seen.add(catalogueId);

                MagDbItem local = localByCatalogue.get(catalogueId);
                cb.onMessage("Checking catalog: " + catalogueId);

                try {
                    LatestVersion lv = findLatestVersion(ftp, cataloguePath, cb);
                    if (lv == null) {
                        if (local != null) {
                            out.add(local);
                            cb.onMessage("No remote version for " + catalogueId + "; keeping the saved record");
                        } else {
                            cb.onMessage("Skipping (no versions): " + catalogueId);
                        }
                        cb.onProgress(processed, Math.max(total, 1));
                        continue;
                    }

                    if (savedRecordMatchesRemote(local, lv.version)) {
                        out.add(local);
                        cb.onMessage(catalogueId + " " + lv.version + " matches the saved record");
                        cb.onProgress(processed, Math.max(total, 1));
                        continue;
                    }

                    String savedVersion = local == null ? null : local.getCatalogueVersion();
                    out.add(noteRemoteVersion(local, catalogueId, lv.version, lv.date));
                    if (savedVersion == null || savedVersion.isEmpty()) {
                        cb.onMessage(catalogueId + " " + lv.version
                                + " found. Genome groups are read when this version is downloaded.");
                    } else {
                        cb.onMessage(catalogueId + " " + lv.version + " is newer than saved " + savedVersion
                                + ". Saved catalogue kept; genome groups are read on download.");
                    }
                } catch (IOException catalogueError) {
                    if (Thread.currentThread().isInterrupted()) {
                        throw new IOException("Interrupted during repository discovery", catalogueError);
                    }
                    if (local != null) {
                        out.add(local);
                        cb.onMessage("Could not refresh " + catalogueId + " (" + catalogueError.getMessage()
                                + "); keeping the saved record");
                    } else {
                        cb.onMessage("Skipping " + catalogueId + " (" + catalogueError.getMessage() + ")");
                    }
                    if (!ftp.reconnect(cb)) {
                        keepUnseenLocalCatalogues(localByCatalogue, seen, out, cb);
                        cb.onMessage("FTP connection lost; kept the remaining saved catalogues.");
                        return out.toArray(new MagDbItem[0]);
                    }
                }
                cb.onProgress(processed, Math.max(total, 1));
            }

            keepUnseenLocalCatalogues(localByCatalogue, seen, out, cb);

            cb.onMessage("Discovery completed (" + out.size() + " catalogues).");
            return out.toArray(new MagDbItem[0]);
        } catch (IOException e) {
            cb.onError(e);
            throw e;
        } finally {
            ftp.close();
        }
    }

    private static void keepUnseenLocalCatalogues(HashMap<String, MagDbItem> localByCatalogue,
                                                  Set<String> seen,
                                                  List<MagDbItem> out,
                                                  ProgressCallback cb) {
        for (MagDbItem local : localByCatalogue.values()) {
            if (local.getCatalogueID() != null && !seen.contains(local.getCatalogueID())) {
                out.add(local);
                cb.onMessage("Keeping saved catalogue not listed remotely: " + local.getCatalogueID());
            }
        }
    }

    static boolean isRetryableListingFailure(IOException error) {
        if (error == null || Thread.currentThread().isInterrupted()) {
            return false;
        }
        Throwable current = error;
        while (current != null) {
            if (current instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return true;
    }

    private static FTPClient openClient() {
        FTPClient ftp = new FTPClient();
        ftp.setConnectTimeout((int) CONNECT_TIMEOUT.toMillis());
        ftp.setDefaultTimeout((int) LIST_TIMEOUT.toMillis());
        ftp.setDataTimeout(LIST_TIMEOUT);
        ftp.setControlKeepAliveTimeout(Duration.ofMinutes(1));
        return ftp;
    }

    private static final class FtpSession {
        private FTPClient client;

        FtpSession(FTPClient client) {
            this.client = client;
        }

        void connect() throws IOException {
            client.connect(SERVER, PORT);
            client.setSoTimeout((int) LIST_TIMEOUT.toMillis());
            client.login(USER, PASS);
            client.enterLocalPassiveMode();
        }

        boolean reconnect(ProgressCallback cb) {
            close();
            client = openClient();
            try {
                connect();
                cb.onMessage("Reconnected to " + SERVER);
                return true;
            } catch (IOException e) {
                cb.onMessage("Reconnect failed: " + e.getMessage());
                return false;
            }
        }

        FTPFile[] listFiles(String path, ProgressCallback cb) throws IOException {
            try {
                return client.listFiles(path);
            } catch (IOException first) {
                if (!isRetryableListingFailure(first)) {
                    throw first;
                }
                cb.onMessage("FTP listing stalled (" + first.getMessage() + "); reconnecting");
                if (!reconnect(cb)) {
                    throw first;
                }
                return client.listFiles(path);
            }
        }

        void close() {
            try {
                if (client != null && client.isConnected()) {
                    client.logout();
                    client.disconnect();
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static boolean isCatalogueName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return !lower.equals(".") && !lower.equals("..");
    }

    private static int[] versionNumbers(String name) {
        String raw = name;
        if (raw != null && !raw.isEmpty() && (raw.charAt(0) == 'v' || raw.charAt(0) == 'V')) {
            raw = raw.substring(1);
        }
        if (raw == null || raw.isEmpty()) {
            return new int[0];
        }
        String[] parts = raw.split("\\.");
        int[] numbers = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                numbers[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException e) {
                numbers[i] = 0;
            }
        }
        return numbers;
    }

    private static LatestVersion findLatestVersion(FtpSession ftp, String cataloguePath, ProgressCallback cb) throws IOException {
        FTPFile[] versions = ftp.listFiles(cataloguePath, cb);
        if (versions == null || versions.length == 0) return null;

        String bestName = null;
        Date bestDate = null;

        for (FTPFile f : versions) {
            if (f == null || !f.isDirectory()) continue;
            String name = f.getName();
            if (!isCatalogueVersionName(name)) continue;

            if (bestName == null || compareCatalogueVersions(name, bestName) > 0) {
                bestName = name;
                bestDate = f.getTimestamp() != null ? f.getTimestamp().getTime() : new Date();
            }
        }

        if (bestName == null) return null;
        return new LatestVersion(bestName, bestDate);
    }

    private static final class LatestVersion {
        final String version;
        final Date date;

        LatestVersion(String version, Date date) {
            this.version = version;
            this.date = date;
        }
    }
}
