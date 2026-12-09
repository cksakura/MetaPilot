package uk.ac.quadram.metapilot.dbSearch.diann;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import uk.ac.quadram.metapilot.task.dia.DiaLibSearchPar;
import uk.ac.quadram.metapilot.task.dia.par.MetaParameterDia;

class DiannReportedQuantTest {

	@TempDir
	Path tmp;

	@Test
	void reportedQuantCommandFollowsBothSwitches() {
		MetaParameterDia params = new MetaParameterDia();
		DiannParameter par = new DiannParameter();
		par.setMatrices(true);
		DiannReportedQuant.apply(par, params);
		String on = par.generateLibSearch(new DiaLibSearchPar(), tmp.resolve("out.parquet").toString(), "lib.parquet");
		assertTrue(on.contains("--reanalyse "));
		assertFalse(on.contains("--no-norm"));

		params.setDiannNormalize(false);
		params.setDiannMbr(false);
		DiannReportedQuant.apply(par, params);
		String off = par.generateLibSearch(new DiaLibSearchPar(), tmp.resolve("out.parquet").toString(), "lib.parquet");
		assertFalse(off.contains("--reanalyse "));
		assertTrue(off.contains("--no-norm "));
	}

	@Test
	void aMissingStampMeansBothOnAndADifferentRequestClearsOutputs() throws Exception {
		Path dir = Files.createDirectories(tmp.resolve("combined"));
		Path matrix = Files.writeString(dir.resolve("combined.pr_matrix.tsv"), "h\n");
		Path parquet = Files.writeString(dir.resolve("combined.parquet"), "h");
		assertTrue(DiannReportedQuant.matches(dir.toFile(), true, true));
		assertFalse(DiannReportedQuant.matches(dir.toFile(), true, false));

		MetaParameterDia params = new MetaParameterDia();
		params.setDiannMbr(false);
		DiannReportedQuant.prepare(dir.toFile(), params, matrix.toFile(), parquet.toFile());
		assertFalse(matrix.toFile().exists());
		assertFalse(parquet.toFile().exists());

		params.setDiannNormalize(false);
		DiannReportedQuant.record(dir.toFile(), params);
		assertTrue(DiannReportedQuant.matches(dir.toFile(), false, false));
		assertFalse(DiannReportedQuant.matches(dir.toFile(), true, true));
	}
}
