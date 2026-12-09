package uk.ac.quadram.metapilot.quant.flashLFQ;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FlashLfqSettingsTest {

	@TempDir
	Path tempDir;

	@Test
	void readsTheNormalizeLine() throws Exception {
		Files.writeString(tempDir.resolve(FlashLfqSettings.FILE_NAME), "MatchBetweenRuns = true\nNormalize = true\n");
		assertEquals(Boolean.TRUE, FlashLfqSettings.readNormalize(tempDir.toFile()));
		assertTrue(FlashLfqSettings.matches(tempDir.toFile(), true));
		assertFalse(FlashLfqSettings.matches(tempDir.toFile(), false));
	}

	@Test
	void missingOrUnreadableLineDoesNotMatch() throws Exception {
		assertNull(FlashLfqSettings.readNormalize(tempDir.toFile()));
		assertFalse(FlashLfqSettings.matches(tempDir.toFile(), true));
		Files.writeString(tempDir.resolve(FlashLfqSettings.FILE_NAME), "Normalize = false # off\n");
		assertEquals(Boolean.FALSE, FlashLfqSettings.readNormalize(tempDir.toFile()));
		Files.writeString(tempDir.resolve(FlashLfqSettings.FILE_NAME), "Other = true\n");
		assertNull(FlashLfqSettings.readNormalize(tempDir.toFile()));
		assertFalse(FlashLfqSettings.matches(tempDir.toFile(), false));
	}
}
