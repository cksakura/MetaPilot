package uk.ac.quadram.metapilot.dbSearch.fragpipe;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.HashMap;

import uk.ac.quadram.metapilot.core.fragpipe.FragpipeWorkflowPaths;
import uk.ac.quadram.metapilot.task.common.gui.ModificationsPanel;

public class FragpipeWorkflow {

	private HashMap<String, FragpipeWorkflowItem> valueMap;

	public static final int defaultWorkflow = 0;
	public static final int LFQ_MBRWorkflow = 1;
	public static final int openWorkflow = 2;
	public static final int silacWorkflow = 3;
	public static final int TMTWorkflow = 4;
	public static final int TMTProWorkflow = 5;

	protected static String[] workflowTypes = new String[] { "Basic-Search.workflow", "LFQ-MBR.workflow",
			"Open.workflow", "SILAC3.workflow", "TMT10.workflow", "TMT16.workflow" };

	private FragpipeWorkflow(HashMap<String, FragpipeWorkflowItem> valueMap) {
		this.valueMap = valueMap;
	}

	public static FragpipeWorkflow parse(File workflowFolder, String workflowName) throws IOException {
		if (!workflowName.endsWith(".workflow")) {
			workflowName += ".workflow";
		}
		File workflowFile = new File(workflowFolder, workflowName);
		FragpipeWorkflow fragpipeWorkflow = parse(workflowFile);

		return fragpipeWorkflow;
	}

	public static FragpipeWorkflow parse(String params) throws IOException {
		return parse(new File(params));
	}

	public static FragpipeWorkflow parse(File params) throws IOException {
		if (params == null || !params.exists()) {
			return null;
		}
		HashMap<String, FragpipeWorkflowItem> valueMap = new HashMap<String, FragpipeWorkflowItem>();

		int id = 1;
		BufferedReader reader = new BufferedReader(new FileReader(params));
		String line = null;
		while ((line = reader.readLine()) != null) {
			if (line.startsWith("#")) {
				continue;
			}

			int l1 = line.indexOf("=");
			if (l1 < 0) {
				continue;
			}

			String key = line.substring(0, l1).trim();
			String value = line.substring(l1 + 1).trim();

			FragpipeWorkflowItem item = new FragpipeWorkflowItem(id++, key, value);
			valueMap.put(key, item);
		}
		reader.close();

		FragpipeWorkflow parameter = new FragpipeWorkflow(valueMap);
		return parameter;
	}

	public void config(File output) throws IOException {
		export(output);
	}

	public void setEnzyme(String enzyme, String cutAfter, String notCut, int termini, int miss) {
		valueMap.get("msfragger.misc.fragger.enzyme-dropdown-1").setValue(enzyme);
		valueMap.get("msfragger.search_enzyme_name_1").setValue(enzyme);
		valueMap.get("msfragger.search_enzyme_cut_1").setValue(cutAfter);
		valueMap.get("msfragger.search_enzyme_nocut_1").setValue(notCut);
		valueMap.get("msfragger.num_enzyme_termini").setValue(String.valueOf(termini));
		valueMap.get("msfragger.allowed_missed_cleavage_1").setValue(String.valueOf(miss));
	}

	public String getCleavateAt() {
		return valueMap.get("msfragger.search_enzyme_cut_1").value;
	}
	
	/**
	 * {@code write_uncalibrated_mzml}. For a {@code .raw} or {@code .d} input,
	 * MSFragger also writes {@code <run>_uncalibrated.mzML} beside it. The
	 * identification rate is counted from that file.
	 */
	public void setWriteUncalibratedMzml(boolean write) {
		String key = "msfragger.write_uncalibrated_mzml";
		String value = Boolean.toString(write);
		if (valueMap.containsKey(key)) {
			valueMap.get(key).setValue(value);
		} else {
			valueMap.put(key, new FragpipeWorkflowItem(valueMap.size() + 1, key, value));
		}
	}

	public void setDatabase(String database) {
		String formattedDatabase = FragpipeWorkflowPaths.formatDatabasePath(database);
		if (valueMap.containsKey("database.db-path")) {
			valueMap.get("database.db-path").setValue(formattedDatabase);
		} else {
			valueMap.put("database.db-path", new FragpipeWorkflowItem(0, "database.db-path", formattedDatabase));
		}
	}

	public void setIonMobility(boolean ionMobility) {
		if (ionMobility) {
			valueMap.get("workflow.input.data-type.im-ms").setValue("true");
			valueMap.get("workflow.input.data-type.regular-ms").setValue("false");
		} else {
			valueMap.get("workflow.input.data-type.im-ms").setValue("false");
			valueMap.get("workflow.input.data-type.regular-ms").setValue("true");
		}
	}

	/**
	 * for the unit, 0=Daltons, 1=ppm
	 * 
	 * @param massTol
	 * @param unit
	 * @param trueTol
	 * @param trueUnit
	 */
	public void setPrecursorMassTol(double massTol, int unit, double trueTol, int trueUnit) {
		this.valueMap.get("msfragger.precursor_mass_lower").setValue(String.valueOf(-massTol));
		this.valueMap.get("msfragger.precursor_mass_upper").setValue(String.valueOf(massTol));
		this.valueMap.get("msfragger.precursor_true_tolerance").setValue(String.valueOf(trueTol));
		this.valueMap.get("msfragger.precursor_mass_units").setValue(String.valueOf(unit));
		this.valueMap.get("msfragger.precursor_true_units").setValue(String.valueOf(trueUnit));
	}

	public void setFragmentMassTol(double massTol, int unit) {
		this.valueMap.get("msfragger.fragment_mass_tolerance").setValue(String.valueOf(massTol));
		this.valueMap.get("msfragger.fragment_mass_units").setValue(String.valueOf(unit));
	}

	/**
	 * Set modifications from UI panel data
	 * 
	 * @param fixedMods    List of fixed modifications from UI
	 * @param variableMods List of variable modifications from UI
	 */
	public void setModifications(java.util.List<ModificationsPanel.FixedModificationRow> fixedMods,
			java.util.List<ModificationsPanel.VariableModificationRow> variableMods) {

		// Build fixed modifications string with correct format and order
		StringBuilder fixedModsStr = new StringBuilder();

		// Define the expected order and site names for fixed modifications
		String[] expectedSites = { "C-Term Peptide", "N-Term Peptide", "C-Term Protein", "N-Term Protein",
				"G (glycine)", "A (alanine)", "S (serine)", "P (proline)", "V (valine)", "T (threonine)",
				"C (cysteine)", "L (leucine)", "I (isoleucine)", "N (asparagine)", "D (aspartic acid)", "Q (glutamine)",
				"K (lysine)", "E (glutamic acid)", "M (methionine)", "H (histidine)", "F (phenylalanine)",
				"R (arginine)", "Y (tyrosine)", "W (tryptophan)", "B ", "J", "O", "U", "X", "Z" };

		// Create a map of UI site names to expected site names
		java.util.Map<String, String> siteMapping = new java.util.HashMap<>();
		siteMapping.put("peptide c-term", "C-Term Peptide");
		siteMapping.put("peptide n-term", "N-Term Peptide");
		siteMapping.put("protein c-term", "C-Term Protein");
		siteMapping.put("protein n-term", "N-Term Protein");
		siteMapping.put("A", "A (alanine)");
		siteMapping.put("R", "R (arginine)");
		siteMapping.put("N", "N (asparagine)");
		siteMapping.put("D", "D (aspartic acid)");
		siteMapping.put("C", "C (cysteine)");
		siteMapping.put("E", "E (glutamic acid)");
		siteMapping.put("Q", "Q (glutamine)");
		siteMapping.put("G", "G (glycine)");
		siteMapping.put("H", "H (histidine)");
		siteMapping.put("I", "I (isoleucine)");
		siteMapping.put("L", "L (leucine)");
		siteMapping.put("K", "K (lysine)");
		siteMapping.put("M", "M (methionine)");
		siteMapping.put("F", "F (phenylalanine)");
		siteMapping.put("P", "P (proline)");
		siteMapping.put("S", "S (serine)");
		siteMapping.put("T", "T (threonine)");
		siteMapping.put("W", "W (tryptophan)");
		siteMapping.put("Y", "Y (tyrosine)");
		siteMapping.put("V", "V (valine)");

		// Create a map of UI modifications for quick lookup
		java.util.Map<String, Double> modMap = new java.util.HashMap<>();
		for (ModificationsPanel.FixedModificationRow mod : fixedMods) {
			modMap.put(mod.getSite(), mod.getDeltaMass());
		}

		// Build the fixed modifications string in the expected order
		boolean first = true;
		for (String expectedSite : expectedSites) {
			// Find the corresponding UI site name
			String uiSite = null;
			for (java.util.Map.Entry<String, String> entry : siteMapping.entrySet()) {
				if (entry.getValue().equals(expectedSite)) {
					uiSite = entry.getKey();
					break;
				}
			}

			// Get the mass value (default to 0.0 if not found)
			double mass = 0.0;
			if (uiSite != null && modMap.containsKey(uiSite)) {
				mass = modMap.get(uiSite);
			}

			// Add to the string
			if (!first) {
				fixedModsStr.append("; ");
			}
			fixedModsStr.append(String.format("%.1f,%s,true,-1", mass, expectedSite));
			first = false;
		}

		// Build variable modifications string with expected format and all 16 slots
		StringBuilder variableModsStr = new StringBuilder();

		// Define the expected variable modification slots in order
		String[] expectedVarModSites = { "M", "[^", "STY", "nQnC", "nE", "K", "R", "K", "R", "site_10", "site_11",
				"site_12", "site_13", "site_14", "site_15", "site_16" };

		// Create a map of UI modification names to expected format
		java.util.Map<String, String> varModMapping = new java.util.HashMap<>();
		varModMapping.put("Oxidation", "M");
		varModMapping.put("Acetylation", "[^");
		varModMapping.put("Phosphorylation", "STY");
		varModMapping.put("Deamidation", "nQnC");
		varModMapping.put("Methylation", "K");
		varModMapping.put("Ubiquitination", "K");
		varModMapping.put("Nitrosylation", "C");
		varModMapping.put("Citrullination", "R");

		// Create a map of UI modifications for quick lookup
		java.util.Map<String, ModificationsPanel.VariableModificationRow> varModMap = new java.util.HashMap<>();
		for (ModificationsPanel.VariableModificationRow mod : variableMods) {
			varModMap.put(mod.getModName(), mod);
		}

		// Build the variable modifications string in the expected order
		boolean firstVar = true;
		for (int i = 0; i < expectedVarModSites.length; i++) {
			String expectedSite = expectedVarModSites[i];

			// Find the corresponding UI modification
			ModificationsPanel.VariableModificationRow uiMod = null;
			for (java.util.Map.Entry<String, String> entry : varModMapping.entrySet()) {
				if (entry.getValue().equals(expectedSite)) {
					uiMod = varModMap.get(entry.getKey());
					break;
				}
			}

			// Get the values (defaults if not found)
			double mass = 0.0;
			boolean enabled = false;
			int maxPerPeptide = 1;

			if (uiMod != null) {
				mass = uiMod.getDeltaMass();
				enabled = uiMod.getUse();
				// Set max_per_peptide based on modification type
				if (expectedSite.equals("M") || expectedSite.equals("STY")) {
					maxPerPeptide = 3;
				} else if (expectedSite.equals("[^")) {
					maxPerPeptide = 1;
				} else if (expectedSite.equals("K") || expectedSite.equals("R")) {
					maxPerPeptide = 2;
				} else {
					maxPerPeptide = 1;
				}
			}

			// Add to the string
			if (!firstVar) {
				variableModsStr.append("; ");
			}
			variableModsStr.append(
					String.format("%.5f,%s,%s,%d", mass, expectedSite, enabled ? "true" : "false", maxPerPeptide));
			firstVar = false;
		}

		// Set the modification strings in the workflow
		if (valueMap.containsKey("msfragger.table.fix-mods")) {
			valueMap.get("msfragger.table.fix-mods").setValue(fixedModsStr.toString());
		} else {
			valueMap.put("msfragger.table.fix-mods",
					new FragpipeWorkflowItem(0, "msfragger.table.fix-mods", fixedModsStr.toString()));
		}

		if (valueMap.containsKey("msfragger.table.var-mods")) {
			valueMap.get("msfragger.table.var-mods").setValue(variableModsStr.toString());
		} else {
			valueMap.put("msfragger.table.var-mods",
					new FragpipeWorkflowItem(0, "msfragger.table.var-mods", variableModsStr.toString()));
		}
	}

	public void export(String file) throws IOException {
		export(new File(file));
	}

	public void export(File file) throws IOException {
		PrintWriter writer = new PrintWriter(file);
		FragpipeWorkflowItem[] items = this.valueMap.values().toArray(new FragpipeWorkflowItem[this.valueMap.size()]);
		Arrays.sort(items);

		for (int id = 0; id < items.length; id++) {
			writer.println(items[id]);
		}

		writer.close();
	}

	private static class FragpipeWorkflowItem implements Comparable<FragpipeWorkflowItem> {

		private int id;
		private String key;
		private String value;

		FragpipeWorkflowItem(int id, String key, String value) {
			this.id = id;
			this.key = key;
			this.value = value;
		}

		void setValue(String value) {
			this.value = value;
		}

		public String toString() {
			StringBuilder sb = new StringBuilder();
			String outputValue = "database.db-path".equals(key)
					? FragpipeWorkflowPaths.formatDatabasePath(value)
					: value.replace("\\", "\\\\");
			sb.append(key).append("=").append(outputValue);
			return sb.toString();
		}

		@Override
		public int compareTo(FragpipeWorkflowItem o) {
			// TODO Auto-generated method stub
			return this.id - o.id;
		}
	}
}
