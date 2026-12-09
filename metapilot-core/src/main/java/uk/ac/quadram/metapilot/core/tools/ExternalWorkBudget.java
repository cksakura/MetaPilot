package uk.ac.quadram.metapilot.core.tools;

import java.lang.management.ManagementFactory;

/**
 * How many external-engine processes may run at once, and how many cores each one gets.
 * <p>
 * The Threads setting is a single budget. Process count, cores per process and memory are
 * decided together: each process keeps at least {@code minRamPerTaskGb}, the cores handed
 * out add up to at most the thread budget, and 15% of detected memory stays with the OS.
 * A requested process count can only go down from that ceiling. A hard maximum covers
 * engines that share one installation directory or one database index.
 */
public final class ExternalWorkBudget {

	public static final double USABLE_FRACTION = 0.85;
	private static final long BYTES_PER_GB = 1024L * 1024L * 1024L;

	/**
	 * pFind searches share one {@code bin} directory and one marker FASTA. A Marker4
	 * search does not fit in a few gigabytes; 51 at once on a 256 GB machine aborted
	 * {@code PSSearcher} and {@code ReRanker}. Four at a time is the working ceiling.
	 */
	public static final long PFIND_MIN_RAM_PER_TASK_GB = 32L;
	public static final int PFIND_MIN_THREADS_PER_TASK = 1;
	public static final int PFIND_MAX_PARALLEL = 4;

	/**
	 * Sage uses every logical processor unless {@code RAYON_NUM_THREADS} is set, so
	 * several Sage processes have to be given an explicit share of the thread budget.
	 */
	public static final long SAGE_MIN_RAM_PER_TASK_GB = 32L;
	public static final int SAGE_MIN_THREADS_PER_TASK = 4;
	public static final int SAGE_MAX_PARALLEL = 4;

	/** RAW conversion is disk-bound and holds several GB per file. Past eight, more processes wait on the disk. */
	public static final long CONVERT_MIN_RAM_PER_TASK_GB = 8L;
	public static final int CONVERT_MIN_THREADS_PER_TASK = 1;
	public static final int CONVERT_MAX_PARALLEL = 8;

	/** In-process file reads. Sized by CPU, not by RAM. */
	public static final int FILE_READ_MAX_THREADS = 8;

	private ExternalWorkBudget() {
	}

	public static final class Plan {
		public final int parallelTasks;
		public final int perTaskThreads;
		public final long detectedMemoryGb;
		public final long budgetGb;
		public final int requestedParallel;
		/** True when {@code requestedParallel} was above the safe ceiling and was lowered. */
		public final boolean requestClamped;

		Plan(int parallelTasks, int perTaskThreads, long detectedMemoryGb, long budgetGb, int requestedParallel,
				boolean requestClamped) {
			this.parallelTasks = parallelTasks;
			this.perTaskThreads = perTaskThreads;
			this.detectedMemoryGb = detectedMemoryGb;
			this.budgetGb = budgetGb;
			this.requestedParallel = requestedParallel;
			this.requestClamped = requestClamped;
		}
	}

	public static Plan pfindSearch(long memoryBytes, int totalThreads, int workItems, int requestedParallel) {
		return plan(memoryBytes, totalThreads, workItems, PFIND_MIN_RAM_PER_TASK_GB, PFIND_MIN_THREADS_PER_TASK,
				PFIND_MAX_PARALLEL, requestedParallel);
	}

	public static Plan sageSearch(long memoryBytes, int totalThreads, int workItems, int requestedParallel) {
		return plan(memoryBytes, totalThreads, workItems, SAGE_MIN_RAM_PER_TASK_GB, SAGE_MIN_THREADS_PER_TASK,
				SAGE_MAX_PARALLEL, requestedParallel);
	}

	/** Concurrent RAW / mzML converter processes for this machine and thread budget. */
	public static int conversionProcesses(int totalThreads, int fileCount) {
		return plan(physicalMemoryBytes(), totalThreads, fileCount, CONVERT_MIN_RAM_PER_TASK_GB,
				CONVERT_MIN_THREADS_PER_TASK, CONVERT_MAX_PARALLEL, 0).parallelTasks;
	}

	/**
	 * Threads for reading many independent files in-process. Zero items still returns 1,
	 * because {@code Executors.newFixedThreadPool(0)} throws.
	 */
	public static int fileReadThreads(int itemCount, int processors) {
		if (itemCount <= 0) {
			return 1;
		}
		int cpus = Math.max(1, processors);
		return Math.max(1, Math.min(itemCount, Math.min(cpus, FILE_READ_MAX_THREADS)));
	}

	/**
	 * @param memoryBytes       detected bytes, or {@code <= 0} when memory could not be read
	 *                          (the plan then runs one process)
	 * @param totalThreads      the Threads setting
	 * @param workItems         files or searches still to do
	 * @param minRamPerTaskGb   memory share that must exist before another process starts
	 * @param minThreadsPerTask lower bound used only to cap how many processes the thread
	 *                          budget can support; the last process may receive fewer
	 * @param hardMax           absolute process cap, or {@code <= 0} for none
	 * @param requestedParallel caller override, or {@code <= 0} for the ceiling itself
	 */
	public static Plan plan(long memoryBytes, int totalThreads, int workItems, long minRamPerTaskGb,
			int minThreadsPerTask, int hardMax, int requestedParallel) {
		int threads = Math.max(1, totalThreads);
		int items = Math.max(1, workItems);
		int minThreads = Math.max(1, minThreadsPerTask);
		long minRam = Math.max(1L, minRamPerTaskGb);

		long budgetBytes = memoryBytes > 0 ? (long) (memoryBytes * USABLE_FRACTION) : -1L;
		int memoryLimited = 1;
		long budgetGb = 0L;
		long detectedGb = 0L;
		if (budgetBytes > 0) {
			budgetGb = budgetBytes / BYTES_PER_GB;
			detectedGb = memoryBytes / BYTES_PER_GB;
			memoryLimited = (int) Math.max(1L, budgetGb / minRam);
		}

		int threadLimited = Math.max(1, threads / minThreads);
		int safe = memoryLimited;
		safe = Math.min(safe, threadLimited);
		safe = Math.min(safe, items);
		if (hardMax > 0) {
			safe = Math.min(safe, hardMax);
		}
		safe = Math.max(1, safe);

		int parallel = safe;
		boolean clamped = false;
		if (requestedParallel > 0 && requestedParallel < safe) {
			parallel = requestedParallel;
		} else if (requestedParallel > safe) {
			parallel = safe;
			clamped = true;
		}

		int perTask = Math.max(1, threads / parallel);
		return new Plan(parallel, perTask, detectedGb, budgetGb, requestedParallel, clamped);
	}

	public static long physicalMemoryBytes() {
		try {
			java.lang.management.OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
			if (os instanceof com.sun.management.OperatingSystemMXBean) {
				return ((com.sun.management.OperatingSystemMXBean) os).getTotalMemorySize();
			}
		} catch (Throwable t) {
			return -1L;
		}
		return -1L;
	}
}
