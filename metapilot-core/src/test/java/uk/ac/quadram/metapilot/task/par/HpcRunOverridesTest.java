package uk.ac.quadram.metapilot.task.par;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HpcRunOverridesTest {

    @TempDir
    Path tempDir;

    @Test
    void inputAndOutputReplaceTheParameterFileList() throws Exception {
        Path cohort = tempDir.resolve("cohort");
        Files.createDirectories(cohort);
        Files.createFile(cohort.resolve("b.mzML"));
        Files.createFile(cohort.resolve("a.raw"));
        Files.createDirectories(cohort.resolve("nested"));
        Files.createFile(cohort.resolve("nested").resolve("c.raw"));
        Path out = tempDir.resolve("results");

        MetaBaseParameter params = template();
        HpcRunOverrides.apply(params, cohort.toString(), out.toString());

        assertEquals(2, params.getMetadata().getRawFileCount());
        assertTrue(params.getMetadata().getRawFiles()[0].endsWith("a.raw"));
        assertTrue(params.getMetadata().getRawFiles()[1].endsWith("b.mzML"));
        assertEquals("a", params.getMetadata().getExpNames()[0]);
        assertEquals("b", params.getMetadata().getExpNames()[1]);
        assertEquals(out.toFile().getAbsolutePath(), params.getResult());
        assertEquals("/data/host/human.fasta", params.getHostDB());
        assertEquals("Trypsin", params.getEnzyme());
        assertEquals("Treated", params.getMetadata().getMetaInfo()[0][0]);
        assertEquals("", params.getMetadata().getMetaInfo()[1][0]);
    }

    @Test
    void neitherArgumentLeavesTheLoadedParameters() {
        MetaBaseParameter params = template();
        HpcRunOverrides.apply(params, null, "  ");
        assertEquals("C:/local/old.raw", params.getMetadata().getRawFiles()[0]);
        assertEquals("D:/local/out", params.getResult());
    }

    @Test
    void oneArgumentIsRejected() {
        MetaBaseParameter params = template();
        IllegalArgumentException missingOut = assertThrows(IllegalArgumentException.class,
                () -> HpcRunOverrides.apply(params, tempDir.toString(), null));
        assertTrue(missingOut.getMessage().contains("--input and --out"));
        assertEquals("C:/local/old.raw", params.getMetadata().getRawFiles()[0]);
    }

    private MetaBaseParameter template() {
        MetaData metadata = new MetaData(
                new String[] { "C:/local/old.raw", "C:/local/other.raw" },
                new String[] { "a", "GuiName" },
                new int[] { 1, 1 },
                new int[] { 1, 1 });
        MetaBaseParameter params = new MetaBaseParameter("DIA_MARKER", metadata, "D:/local/out", "human-gut",
                true, "/data/host/human.fasta", "DIA", 1, 8, true);
        params.setEnzyme("Trypsin");
        SampleMetadata.apply(metadata, List.of(
                new String[] { "a", "", "", "", "Treated", "", "", "", "", "" },
                new String[] { "GuiName", "", "", "", "Control", "", "", "", "", "" }));
        return params;
    }
}
