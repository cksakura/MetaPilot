package uk.ac.quadram.metapilot.core.runner;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.json.JSONObject;

import uk.ac.quadram.metapilot.quant.flashLFQ.FlashLfqSettings;
import uk.ac.quadram.metapilot.task.dda.mag.par.DDAMagOpenSearchParameterIO;
import uk.ac.quadram.metapilot.task.dda.mag.par.DDAMagOpenSearchParameters;
import uk.ac.quadram.metapilot.task.dda.mag.par.DDAMagPfindParameterIO;
import uk.ac.quadram.metapilot.task.dda.mag.par.DDAMagPfindParameters;

class FlashLfqNormalizeTest {

	@TempDir
	Path tmp;

	@Test
	void openSearchParameterDefaultsToOnAndRoundTrips() throws Exception {
		DDAMagOpenSearchParameters params = new DDAMagOpenSearchParameters();
		assertTrue(params.isFlashLfqNormalize());
		assertTrue(params.isFlashLfqMbr());
		params.setResult(tmp.toString());
		params.setFlashLfqNormalize(false);
		params.setFlashLfqMbr(false);
		DDAMagOpenSearchParameterIO io = new DDAMagOpenSearchParameterIO();
		assertTrue(io.saveAnalysisParameters(tmp.toString(), params));
		File saved = tmp.resolve("mag_opensearch_analysis_parameters.json").toFile();
		DDAMagOpenSearchParameters loaded = io.loadParameters(saved);
		assertFalse(loaded.isFlashLfqNormalize());
		assertFalse(loaded.isFlashLfqMbr());

		JSONObject json = new JSONObject(Files.readString(saved.toPath()));
		json.getJSONObject("additional_parameters").remove("flashlfq_normalize");
		json.getJSONObject("additional_parameters").remove("flashlfq_mbr");
		File old = tmp.resolve("old.json").toFile();
		Files.writeString(old.toPath(), json.toString());
		assertTrue(io.loadParameters(old).isFlashLfqNormalize());
		assertTrue(io.loadParameters(old).isFlashLfqMbr());
	}

	@Test
	void pFindParameterDefaultsToOnAndRoundTrips() throws Exception {
		DDAMagPfindParameters params = new DDAMagPfindParameters();
		assertTrue(params.isFlashLfqNormalize());
		assertTrue(params.isFlashLfqMbr());
		params.setFlashLfqNormalize(false);
		params.setFlashLfqMbr(false);
		DDAMagPfindParameterIO io = new DDAMagPfindParameterIO();
		assertTrue(io.saveAnalysisParameters(tmp.toString(), params));
		File saved = tmp.resolve("mag_pfind_analysis_parameters.json").toFile();
		assertFalse(io.loadParameters(saved).isFlashLfqNormalize());
		assertFalse(io.loadParameters(saved).isFlashLfqMbr());

		JSONObject json = new JSONObject(Files.readString(saved.toPath()));
		json.getJSONObject("additional_parameters").remove("flashlfq_normalize");
		json.getJSONObject("additional_parameters").remove("flashlfq_mbr");
		File old = tmp.resolve("old-pfind.json").toFile();
		Files.writeString(old.toPath(), json.toString());
		assertTrue(io.loadParameters(old).isFlashLfqNormalize());
		assertTrue(io.loadParameters(old).isFlashLfqMbr());
	}

	@Test
	void stepFPassesTheParameterToFlashLfq() {
		DDAMagOpenSearchParameters params = new DDAMagOpenSearchParameters();
		assertTrue(MagOpenSearchHeadlessRunner.requestedFlashLfqNormalize(params));
		assertTrue(MagOpenSearchHeadlessRunner.requestedFlashLfqMbr(params));
		params.setFlashLfqNormalize(false);
		params.setFlashLfqMbr(false);
		assertFalse(MagOpenSearchHeadlessRunner.requestedFlashLfqNormalize(params));
		assertFalse(MagOpenSearchHeadlessRunner.requestedFlashLfqMbr(params));
	}

	@Test
	void quantificationRerunsWhenTheSavedSettingDiffers() throws Exception {
		Path combined = Files.createDirectories(tmp.resolve("combined"));
		File validated = Files.writeString(combined.resolve("validated_psms.tsv"), "header\n").toFile();
		File quantified = Files.writeString(combined.resolve("QuantifiedPeptides.tsv"), "header\nrow\n").toFile();
		Files.writeString(combined.resolve(FlashLfqSettings.FILE_NAME), "Normalize = true\n");
		long now = System.currentTimeMillis();
		validated.setLastModified(now - 10_000L);
		quantified.setLastModified(now);

		assertTrue(MagOpenSearchHeadlessRunner.flashLfqQuantificationCurrent(quantified, validated, true, true));
		assertFalse(MagOpenSearchHeadlessRunner.flashLfqQuantificationCurrent(quantified, validated, false, true));
		assertFalse(MagOpenSearchHeadlessRunner.flashLfqQuantificationCurrent(quantified, validated, true, false));

		Files.writeString(combined.resolve(FlashLfqSettings.FILE_NAME), "Normalize = false\n");
		assertFalse(MagOpenSearchHeadlessRunner.flashLfqQuantificationCurrent(quantified, validated, true, true));
		assertTrue(MagOpenSearchHeadlessRunner.flashLfqQuantificationCurrent(quantified, validated, false, true));

		Files.delete(combined.resolve(FlashLfqSettings.FILE_NAME));
		assertFalse(MagOpenSearchHeadlessRunner.flashLfqQuantificationCurrent(quantified, validated, false, true));
	}

	@Test
	void matchBetweenRunsOffRemovesOnlyMbrIntensities() throws Exception {
		Path combined = Files.createDirectories(tmp.resolve("mbr"));
		File quantified = combined.resolve("QuantifiedPeptides.tsv").toFile();
		Files.writeString(quantified.toPath(),
				"Sequence\tIntensity_S1\tDetection Type_S1\tIntensity_S2\tDetection Type_S2\n"
						+ "PEPTIDE\t10\tMBR\t20\tMSMS\n");
		assertTrue(FlashLfqSettings.removeMatchBetweenRuns(quantified) == 1);
		String text = Files.readString(quantified.toPath());
		assertTrue(text.contains("0\tMBR_removed\t20\tMSMS"));
		Files.writeString(combined.resolve(FlashLfqSettings.FILE_NAME), "Normalize = true\n");
		FlashLfqSettings.writeChoices(combined.toFile(), true, false);
		assertTrue(FlashLfqSettings.choicesMatch(combined.toFile(), true, false));
		assertFalse(FlashLfqSettings.choicesMatch(combined.toFile(), true, true));
	}
}
