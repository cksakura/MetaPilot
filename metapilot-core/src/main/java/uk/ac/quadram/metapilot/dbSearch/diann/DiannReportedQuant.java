package uk.ac.quadram.metapilot.dbSearch.diann;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;

import uk.ac.quadram.metapilot.task.dia.par.MetaParameterDia;

/**
 * Normalisation and match-between-runs for the reported DIA-NN quant search.
 * A missing stamp means both were on, which is what existing results did.
 */
public final class DiannReportedQuant {

	public static final String STAMP_NAME = "diann_quant_mode.tsv";

	private DiannReportedQuant() {
	}

	public static void apply(DiannParameter par, Object params) {
		if (par == null) {
			return;
		}
		par.setCrossRunNormalization(normalize(params));
		par.setReanalyse(matchBetweenRuns(params));
	}

	public static boolean normalize(Object params) {
		return !(params instanceof MetaParameterDia) || ((MetaParameterDia) params).isDiannNormalize();
	}

	public static boolean matchBetweenRuns(Object params) {
		return !(params instanceof MetaParameterDia) || ((MetaParameterDia) params).isDiannMbr();
	}

	/**
	 * Deletes the reported quant outputs when the saved mode is not the requested
	 * one, so a later existence check runs the search again.
	 */
	public static void prepare(File outputDir, Object params, File... outputs) {
		if (outputDir == null || matches(outputDir, normalize(params), matchBetweenRuns(params))) {
			return;
		}
		if (outputs != null) {
			for (File output : outputs) {
				if (output != null && output.isFile()) {
					output.delete();
				}
			}
		}
		File stamp = new File(outputDir, STAMP_NAME);
		if (stamp.isFile()) {
			stamp.delete();
		}
	}

	public static void record(File outputDir, Object params) {
		if (outputDir == null) {
			return;
		}
		if (!outputDir.isDirectory() && !outputDir.mkdirs()) {
			throw new UncheckedIOException(new IOException("Could not create " + outputDir.getAbsolutePath()));
		}
		String text = "normalize\t" + normalize(params) + System.lineSeparator() + "mbr\t" + matchBetweenRuns(params)
				+ System.lineSeparator();
		try {
			Files.writeString(new File(outputDir, STAMP_NAME).toPath(), text);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public static boolean matches(File outputDir, boolean normalize, boolean matchBetweenRuns) {
		if (outputDir == null) {
			return false;
		}
		File stamp = new File(outputDir, STAMP_NAME);
		if (!stamp.isFile()) {
			return normalize && matchBetweenRuns;
		}
		Boolean recordedNormalize = null;
		Boolean recordedMbr = null;
		try {
			for (String line : Files.readAllLines(stamp.toPath())) {
				String[] parts = line.split("\t", -1);
				if (parts.length < 2) {
					continue;
				}
				String value = parts[1].trim();
				Boolean parsed = "true".equalsIgnoreCase(value) ? Boolean.TRUE
						: "false".equalsIgnoreCase(value) ? Boolean.FALSE : null;
				if ("normalize".equals(parts[0].trim())) {
					recordedNormalize = parsed;
				} else if ("mbr".equals(parts[0].trim())) {
					recordedMbr = parsed;
				}
			}
		} catch (IOException e) {
			return false;
		}
		return recordedNormalize != null && recordedMbr != null && recordedNormalize.booleanValue() == normalize
				&& recordedMbr.booleanValue() == matchBetweenRuns;
	}
}
