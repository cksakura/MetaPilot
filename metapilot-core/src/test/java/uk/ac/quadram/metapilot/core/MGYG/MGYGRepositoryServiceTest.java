package uk.ac.quadram.metapilot.core.MGYG;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.net.SocketTimeoutException;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import uk.ac.quadram.metapilot.task.mag.MagDbConfigIO;
import uk.ac.quadram.metapilot.task.mag.MagDbItem;
import uk.ac.quadram.metapilot.task.mag.MagDbItem.MagVersion;

class MGYGRepositoryServiceTest {

	@Test
	void versionOrderIgnoresTimestampsAndNonVersionNames() {
		assertTrue(MGYGRepositoryService.isCatalogueVersionName("v2.0.2"));
		assertTrue(MGYGRepositoryService.isCatalogueVersionName("v3.0"));
		assertFalse(MGYGRepositoryService.isCatalogueVersionName("README.txt"));
		assertFalse(MGYGRepositoryService.isCatalogueVersionName("species_catalogue"));
		assertTrue(MGYGRepositoryService.compareCatalogueVersions("v3.0", "v2.0.2") > 0);
		assertTrue(MGYGRepositoryService.compareCatalogueVersions("v2.0.10", "v2.0.2") > 0);
		assertTrue(MGYGRepositoryService.compareCatalogueVersions("v2.0.2", "v2.0") > 0);
		assertEquals(0, MGYGRepositoryService.compareCatalogueVersions("v2.0", "v2"));
	}

	@Test
	void readTimeoutIsRetriedInsteadOfAbortingTheCheck() {
		assertTrue(MGYGRepositoryService.isRetryableListingFailure(new SocketTimeoutException("Read timed out")));
	}

	@Test
	void unchangedVersionKeepsTheSavedRecord() {
		MagDbItem saved = savedHumanGut();
		assertTrue(MGYGRepositoryService.savedRecordMatchesRemote(saved, "v2.0.2"));
		assertFalse(MGYGRepositoryService.savedRecordMatchesRemote(saved, "v3.0"));

		saved.getLatestVersion().setSpeciesCount(0);
		assertTrue(MGYGRepositoryService.savedRecordMatchesRemote(saved, "v2.0.2"));
	}

	@Test
	void newVersionKeepsSavedCatalogueWithoutListingGenomes(@TempDir File tmp) throws Exception {
		File repo = new File(tmp, "human-gut");
		MagDbItem saved = savedHumanGut();
		saved.setRepositoryFile(repo);
		saved.addModel("gut-model", 10, 20, 0.9, 0.1);
		saved.addPepLib("gut-lib", 100, "Trypsin/P", 1, true);

		Date remoteDate = new Date(1_700_000_000_000L);
		MagDbItem updated = MGYGRepositoryService.noteRemoteVersion(saved, "human-gut", "v3.0", remoteDate);
		MagDbItem again = MGYGRepositoryService.noteRemoteVersion(updated, "human-gut", "v3.0", remoteDate);

		assertTrue(updated == saved);
		assertTrue(again == saved);
		assertEquals(2, updated.getVersionList().size());
		assertEquals(repo, updated.getRepositoryFile());
		assertEquals("v3.0", updated.getCatalogueVersion());
		assertEquals(0, updated.getSpeciesCount());
		assertEquals("original_db", updated.getLatestVersion().getDbName());
		assertEquals("eggNOG", updated.getLatestVersion().getFuncName());
		assertEquals("genomes-all_metadata.tsv", updated.getLatestVersion().getTaxName());
		assertFalse(updated.getLatestVersion().isLocalAvailable());
		assertEquals(1, updated.getMagModels().length);
		assertEquals(1, updated.getMagPepLibs().length);
		assertEquals(List.of("MGYG000000001"), updated.getMgygNameMap().get("MGYG0000000"));

		MagVersion previous = updated.getVersionList().get(0);
		assertEquals("v2.0.2", previous.getCatalogueVersion());
		assertTrue(previous.isLocalAvailable());
		assertEquals(4744, previous.getSpeciesCount());

		File registry = new File(tmp, "MAGDB_1_0.json");
		MagDbConfigIO.export(new MagDbItem[][] { new MagDbItem[] { updated }, new MagDbItem[0] }, registry);
		MagDbItem loaded = MagDbConfigIO.parse(registry)[0][0];
		assertEquals("human-gut", loaded.getCatalogueID());
		assertEquals(repo.getAbsolutePath(), loaded.getRepositoryFile().getAbsolutePath());
		assertEquals("v3.0", loaded.getCatalogueVersion());
		assertEquals(0, loaded.getSpeciesCount());
		assertEquals(4744, loaded.getVersionList().get(0).getSpeciesCount());
		assertTrue(loaded.getVersionList().get(0).isLocalAvailable());
		assertEquals(List.of("MGYG000000001"), loaded.getMgygNameMap().get("MGYG0000000"));
		assertEquals("gut-model", loaded.getMagModels()[0].getModelName());
		assertEquals("gut-lib", loaded.getMagPepLibs()[0].getLibName());
		assertEquals("original_db", loaded.getLatestVersion().getDbName());
		assertEquals("eggNOG", loaded.getLatestVersion().getFuncName());
		assertEquals("genomes-all_metadata.tsv", loaded.getLatestVersion().getTaxName());
	}

	private static MagDbItem savedHumanGut() {
		MagDbItem item = new MagDbItem("human-gut", "MGYG", new File("repo"));
		item.addVersion("v2.0.2", 4744, new Date(1_600_000_000_000L), true, "original_db", "eggNOG",
				"genomes-all_metadata.tsv");
		item.addMgygName("MGYG0000000", "MGYG000000001");
		return item;
	}
}
