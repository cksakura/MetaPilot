package uk.ac.quadram.metapilot.task.par;

import java.io.File;
import java.util.List;

import org.json.JSONObject;

/**
 * Replaces the raw-file list and result directory on an already loaded parameter
 * object. The parameter JSON file is not written.
 */
public final class HpcRunOverrides {

    private HpcRunOverrides() {
    }

    /**
     * When both arguments are set, {@code inputDir} supplies every supported raw
     * file directly in that folder and {@code outputDir} becomes the result
     * directory. Sample metadata from the loaded parameters is kept only where
     * the sample name equals the raw filename stem. Host database, enzyme,
     * modifications, and the other method settings are left as loaded.
     *
     * @throws IllegalArgumentException when only one of the two is set, or when
     *         the input folder cannot be read
     */
    public static void apply(MetaBaseParameter params, String inputDir, String outputDir) {
        if (params == null) {
            throw new IllegalArgumentException("params is null");
        }
        boolean hasInput = inputDir != null && !inputDir.isBlank();
        boolean hasOutput = outputDir != null && !outputDir.isBlank();
        if (!hasInput && !hasOutput) {
            return;
        }
        if (!hasInput || !hasOutput) {
            throw new IllegalArgumentException(
                    "--input and --out must both be set. --input is the folder of raw files; --out is the result folder.");
        }
        MetaData discovered = HpcInputDiscovery.discoverMetaData(inputDir.trim());
        retainSampleMetadataByName(params.getMetadata(), discovered);
        retainIsobaricLabels(params.getMetadata(), discovered);
        params.setMetadata(discovered);
        params.setResult(new File(outputDir.trim()).getAbsolutePath());
    }

    private static void retainSampleMetadataByName(MetaData previous, MetaData discovered) {
        if (previous == null || previous.getMetaInfo() == null || previous.getMetaTypeCount() <= 0) {
            return;
        }
        JSONObject wrapper = new JSONObject();
        wrapper.put(SampleMetadata.JSON_KEY, SampleMetadata.toJson(previous));
        List<String[]> rows = SampleMetadata.fromJson(wrapper);
        SampleMetadata.applyBySampleName(discovered, rows);
    }

    /**
     * Channel names are part of the method. Per-file label columns are copied
     * only when the new file count matches the parameter file, so a different
     * cohort does not inherit another cohort's channel assignment by position.
     */
    private static void retainIsobaricLabels(MetaData previous, MetaData discovered) {
        if (previous == null || previous.getLabelCount() <= 0 || previous.getLabelTitle() == null) {
            return;
        }
        discovered.setLabelTitle(previous.getLabelTitle());
        if (previous.getRawFileCount() == discovered.getRawFileCount()) {
            discovered.setLabelExpNames(previous.getLabelExpNames());
            discovered.setIsobaricReference(previous.getIsobaricReference());
            discovered.setSelectRef(previous.getSelectRef());
            discovered.setRefChannelId(previous.getRefChannelId());
        }
    }
}
