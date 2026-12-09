package uk.ac.quadram.metapilot.quant.flashLFQ;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the {@code Normalize} line FlashLFQ writes beside its peptide table.
 * A missing file or line is not a match: the quantification has to be run again.
 */
public final class FlashLfqSettings {

	public static final String FILE_NAME = "FlashLfqSettings.toml";
	/** Written by MetaPilot. FlashLFQ's own toml cannot record match-between-runs off. */
	public static final String CHOICES_FILE = "flashlfq_quant_choices.tsv";
	static final String MBR = "MBR";
	static final String MBR_REMOVED = "MBR_removed";

	private FlashLfqSettings() {
	}

	public static File settingsFile(File outputDir) {
		return new File(outputDir, FILE_NAME);
	}

	/**
	 * @return the recorded value, or null when the file, the {@code Normalize} line,
	 *         or a true/false value is absent
	 */
	public static Boolean readNormalize(File outputDir) {
		if (outputDir == null) {
			return null;
		}
		File file = settingsFile(outputDir);
		if (!file.isFile()) {
			return null;
		}
		try {
			for (String line : Files.readAllLines(file.toPath())) {
				String trimmed = line.trim();
				if (!trimmed.startsWith("Normalize")) {
					continue;
				}
				int eq = trimmed.indexOf('=');
				if (eq < 0) {
					return null;
				}
				String value = trimmed.substring(eq + 1).trim();
				int comment = value.indexOf('#');
				if (comment >= 0) {
					value = value.substring(0, comment).trim();
				}
				if ("true".equalsIgnoreCase(value)) {
					return Boolean.TRUE;
				}
				if ("false".equalsIgnoreCase(value)) {
					return Boolean.FALSE;
				}
				return null;
			}
		} catch (IOException e) {
			return null;
		}
		return null;
	}

	public static boolean matches(File outputDir, boolean normalize) {
		Boolean recorded = readNormalize(outputDir);
		return recorded != null && recorded.booleanValue() == normalize;
	}

	/**
	 * Normalisation comes from FlashLFQ's toml. Match-between-runs comes from
	 * {@link #CHOICES_FILE}. A missing choices file means match-between-runs was
	 * on, which is what every result written before that file existed did.
	 */
	public static boolean choicesMatch(File outputDir, boolean normalize, boolean matchBetweenRuns) {
		if (!matches(outputDir, normalize)) {
			return false;
		}
		Boolean recorded = readMatchBetweenRuns(outputDir);
		if (recorded == null) {
			return matchBetweenRuns;
		}
		return recorded.booleanValue() == matchBetweenRuns;
	}

	public static Boolean readMatchBetweenRuns(File outputDir) {
		if (outputDir == null) {
			return null;
		}
		File file = new File(outputDir, CHOICES_FILE);
		if (!file.isFile()) {
			return null;
		}
		try {
			for (String line : Files.readAllLines(file.toPath())) {
				String[] parts = line.split("\t", -1);
				if (parts.length >= 2 && "mbr".equals(parts[0].trim())) {
					if ("true".equalsIgnoreCase(parts[1].trim())) {
						return Boolean.TRUE;
					}
					if ("false".equalsIgnoreCase(parts[1].trim())) {
						return Boolean.FALSE;
					}
					return null;
				}
			}
		} catch (IOException e) {
			return null;
		}
		return null;
	}

	public static void writeChoices(File outputDir, boolean normalize, boolean matchBetweenRuns) throws IOException {
		if (outputDir == null) {
			return;
		}
		if (!outputDir.isDirectory() && !outputDir.mkdirs()) {
			throw new IOException("Could not create " + outputDir.getAbsolutePath());
		}
		String text = "normalize\t" + normalize + System.lineSeparator() + "mbr\t" + matchBetweenRuns
				+ System.lineSeparator();
		Files.writeString(new File(outputDir, CHOICES_FILE).toPath(), text);
	}

	/**
	 * Zeros intensities whose detection type is {@code MBR} and marks them
	 * {@code MBR_removed}. FlashLFQ 2.0.0.308 still matches between runs when
	 * {@code --mbr} is omitted, so this is the off switch.
	 */
	public static int removeMatchBetweenRuns(File peptideTable) throws IOException {
		if (peptideTable == null || !peptideTable.isFile()) {
			return 0;
		}
		List<String> lines = Files.readAllLines(peptideTable.toPath());
		if (lines.isEmpty()) {
			return 0;
		}
		String[] title = lines.get(0).split("\t", -1);
		int removed = 0;
		List<String> out = new ArrayList<>(lines.size());
		out.add(lines.get(0));
		for (int r = 1; r < lines.size(); r++) {
			String[] cells = lines.get(r).split("\t", -1);
			for (int i = 0; i < title.length && i < cells.length; i++) {
				if (title[i] == null || !title[i].startsWith("Intensity_")) {
					continue;
				}
				String typeName = "Detection Type_" + title[i].substring("Intensity_".length());
				int type = -1;
				for (int c = 0; c < title.length; c++) {
					if (typeName.equals(title[c])) {
						type = c;
						break;
					}
				}
				if (type >= 0 && type < cells.length && MBR.equals(cells[type])) {
					cells[i] = "0";
					cells[type] = MBR_REMOVED;
					removed++;
				}
			}
			out.add(String.join("\t", cells));
		}
		if (removed > 0) {
			java.nio.file.Path tmp = peptideTable.toPath().resolveSibling(peptideTable.getName() + ".mbr.tmp");
			Files.write(tmp, out);
			try {
				Files.move(tmp, peptideTable.toPath(), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				Files.deleteIfExists(tmp);
				throw e;
			}
		}
		return removed;
	}

	/** Writes the choices file and, when match-between-runs is off, strips MBR intensities. */
	public static int recordRun(File peptideTable, boolean normalize, boolean matchBetweenRuns) throws IOException {
		int removed = 0;
		if (!matchBetweenRuns) {
			removed = removeMatchBetweenRuns(peptideTable);
		}
		if (peptideTable != null) {
			writeChoices(peptideTable.getParentFile(), normalize, matchBetweenRuns);
		}
		return removed;
	}
}
