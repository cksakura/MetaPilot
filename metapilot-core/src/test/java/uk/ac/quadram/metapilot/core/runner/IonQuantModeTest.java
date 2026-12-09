package uk.ac.quadram.metapilot.core.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import uk.ac.quadram.metapilot.core.fragpipe.FragpipeWorkflowFile;
import uk.ac.quadram.metapilot.task.dda.mag.par.DDAMagFragPipeParameters;

class IonQuantModeTest {

	@TempDir
	Path tmp;

	@Test
	void closedSearchWritesBothSwitchesAndOpenSearchForcesMatchBetweenRunsOff() throws Exception {
		Path in = tmp.resolve("in.workflow");
		Files.writeString(in, "ionquant.normalization=1\nionquant.mbr=1\n");
		FragpipeWorkflowFile workflow = FragpipeWorkflowFile.parse(in);
		MagFragPipeHeadlessRunner.applyIonQuant(workflow, false, false);
		assertEquals("0", workflow.get("ionquant.normalization"));
		assertEquals("0", workflow.get("ionquant.mbr"));

		DDAMagFragPipeParameters open = new DDAMagFragPipeParameters();
		open.setSearchMode("Open");
		open.setIonquantMbr(true);
		open.setIonquantNormalization(false);
		assertFalse(MagFragPipeHeadlessRunner.effectiveIonQuantMbr(open));
		assertFalse(open.isIonquantNormalization());

		DDAMagFragPipeParameters closed = new DDAMagFragPipeParameters();
		assertTrue(closed.isIonquantNormalization());
		assertTrue(closed.isIonquantMbr());
		assertTrue(MagFragPipeHeadlessRunner.effectiveIonQuantMbr(closed));
	}

	@Test
	void anExistingWorkflowIsCurrentOnlyWhenBothKeysMatch() throws Exception {
		Path workflow = tmp.resolve("combined.workflow");
		Files.writeString(workflow, "ionquant.normalization=1\nionquant.mbr=0\n");
		assertTrue(MagFragPipeHeadlessRunner.ionQuantCurrent(workflow.toFile(), true, false));
		assertFalse(MagFragPipeHeadlessRunner.ionQuantCurrent(workflow.toFile(), true, true));
		assertFalse(MagFragPipeHeadlessRunner.ionQuantCurrent(workflow.toFile(), false, false));

		Files.writeString(workflow, "database.db-path=x\n");
		assertFalse(MagFragPipeHeadlessRunner.ionQuantCurrent(workflow.toFile(), true, true));
		assertFalse(MagFragPipeHeadlessRunner.ionQuantCurrent(tmp.resolve("missing.workflow").toFile(), true, true));
	}
}
