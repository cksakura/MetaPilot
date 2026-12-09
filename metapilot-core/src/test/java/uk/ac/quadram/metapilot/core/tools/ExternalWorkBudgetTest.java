package uk.ac.quadram.metapilot.core.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ExternalWorkBudgetTest {

	private static final long GB = 1024L * 1024L * 1024L;

	@Test
	void pfindOn256GbWith60ThreadsRunsFourSearchesOfFifteenThreads() {
		ExternalWorkBudget.Plan plan = ExternalWorkBudget.pfindSearch(256L * GB, 60, 156, 0);
		assertEquals(4, plan.parallelTasks);
		assertEquals(15, plan.perTaskThreads);
		assertEquals(60, plan.parallelTasks * plan.perTaskThreads);
		assertFalse(plan.requestClamped);
	}

	@Test
	void requestedPfindParallelismAboveTheCeilingIsLowered() {
		ExternalWorkBudget.Plan plan = ExternalWorkBudget.pfindSearch(256L * GB, 60, 156, 51);
		assertEquals(4, plan.parallelTasks);
		assertTrue(plan.requestClamped);
	}

	@Test
	void requestedPfindParallelismBelowTheCeilingIsKept() {
		ExternalWorkBudget.Plan plan = ExternalWorkBudget.pfindSearch(256L * GB, 60, 156, 2);
		assertEquals(2, plan.parallelTasks);
		assertEquals(30, plan.perTaskThreads);
		assertFalse(plan.requestClamped);
	}

	@Test
	void smallMachineRunsOnePfindSearch() {
		ExternalWorkBudget.Plan plan = ExternalWorkBudget.pfindSearch(16L * GB, 8, 40, 0);
		assertEquals(1, plan.parallelTasks);
		assertEquals(8, plan.perTaskThreads);
	}

	@Test
	void unknownMemoryRunsOneProcess() {
		ExternalWorkBudget.Plan plan = ExternalWorkBudget.pfindSearch(-1L, 60, 156, 0);
		assertEquals(1, plan.parallelTasks);
		assertEquals(60, plan.perTaskThreads);
	}

	@Test
	void perTaskThreadsAreNotInflatedPastTheBudget() {
		ExternalWorkBudget.Plan plan = ExternalWorkBudget.plan(256L * GB, 51, 51, 32L, 1, 4, 0);
		assertEquals(4, plan.parallelTasks);
		assertEquals(12, plan.perTaskThreads);
		assertTrue(plan.parallelTasks * plan.perTaskThreads <= 51);
	}

	@Test
	void sageDividesCoresInsteadOfGivingEveryProcessTheWholeMachine() {
		ExternalWorkBudget.Plan plan = ExternalWorkBudget.sageSearch(256L * GB, 60, 156, 0);
		assertEquals(4, plan.parallelTasks);
		assertEquals(15, plan.perTaskThreads);
	}

	@Test
	void conversionStopsAtEightEvenWhenThreadsAndRamWouldAllowMore() {
		ExternalWorkBudget.Plan plan = ExternalWorkBudget.plan(256L * GB, 60, 156,
				ExternalWorkBudget.CONVERT_MIN_RAM_PER_TASK_GB, ExternalWorkBudget.CONVERT_MIN_THREADS_PER_TASK,
				ExternalWorkBudget.CONVERT_MAX_PARALLEL, 0);
		assertEquals(8, plan.parallelTasks);
	}

	@Test
	void fileReadsFollowCpuNotRam() {
		assertEquals(8, ExternalWorkBudget.fileReadThreads(400, 66));
		assertEquals(4, ExternalWorkBudget.fileReadThreads(4, 66));
		assertEquals(1, ExternalWorkBudget.fileReadThreads(0, 66));
	}
}
