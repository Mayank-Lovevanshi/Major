package com.major.lead_scout.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RagChunkerTest {
    @Test
    void preservesParagraphsAndSectionHeadingsWhenTheyFit() {
        RagChunker chunker = new RagChunker(40, 5);

        List<String> chunks = chunker.chunk("""
                ## Services
                Northstar provides managed cloud security.

                ## Customers
                Northstar serves healthcare organizations.
                """);

        assertEquals(1, chunks.size());
        assertTrue(chunks.getFirst().contains("## Services\nNorthstar"), chunks.toString());
        assertTrue(chunks.getFirst().contains("\n\n## Customers\n"), chunks.toString());
    }

    @Test
    void splitsByTokenBudgetAndOverlapsAdjacentChunks() {
        RagChunker chunker = new RagChunker(5, 2);

        List<String> chunks = chunker.chunk("one two three four five six seven eight nine ten");

        assertEquals(List.of(
                "one two three four five",
                "four five six seven eight",
                "seven eight nine ten"), chunks);
        assertTrue(chunks.stream().allMatch(chunk -> chunk.split("\\s+").length <= 5));
    }

    @Test
    void rejectsInvalidChunkConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> new RagChunker(10, 10));
    }
}
