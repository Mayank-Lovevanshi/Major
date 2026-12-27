package com.major.lead_scout.service;

import java.util.ArrayList;
import java.util.List;

public class RagChunker {
    private static final String SECTION_HEADING =
            "^(?i:#{1,6}\\s+.+)|^[A-Z][A-Z\\d &/-]{2,80}:?$";
    private final int maxTokens;
    private final int overlapTokens;

    public RagChunker(int maxTokens, int overlapTokens) {
        if (maxTokens < 1 || overlapTokens < 0 || overlapTokens >= maxTokens) {
            throw new IllegalArgumentException("RAG chunk token settings are invalid.");
        }
        this.maxTokens = maxTokens;
        this.overlapTokens = overlapTokens;
    }

    public List<String> chunk(String content) {
        if (content == null || content.isBlank()) return List.of();

        List<String> blocks = splitBlocks(content);
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int currentTokens = 0;
        for (String block : blocks) {
            List<String> pieces = splitOversizedBlock(block);
            if (pieces.size() > 1) {
                if (!current.isEmpty()) {
                    chunks.add(current.toString());
                    current.setLength(0);
                    currentTokens = 0;
                }
                chunks.addAll(pieces);
                continue;
            }
            for (String piece : pieces) {
                int pieceTokens = tokenCount(piece);
                int separatorTokens = current.isEmpty() ? 0 : 1;
                if (!current.isEmpty() && currentTokens + separatorTokens + pieceTokens > maxTokens) {
                    String previous = current.toString();
                    chunks.add(previous);
                    current = new StringBuilder(overlapTail(previous,
                            Math.min(overlapTokens, Math.max(0, maxTokens - pieceTokens - 1))));
                    currentTokens = tokenCount(current.toString());
                }
                if (!current.isEmpty()) {
                    current.append("\n\n");
                    currentTokens++;
                }
                current.append(piece);
                currentTokens += pieceTokens;
            }
        }
        if (!current.isEmpty()) chunks.add(current.toString());
        return List.copyOf(chunks);
    }

    private List<String> splitBlocks(String content) {
        List<String> blocks = new ArrayList<>();
        String pendingHeading = null;
        String normalized = content.replace("\r\n", "\n").replace('\r', '\n').trim();
        for (String paragraph : normalized.split("\\n\\s*\\n")) {
            String trimmed = paragraph.trim();
            if (trimmed.isEmpty()) continue;
            String[] lines = trimmed.split("\\n");
            StringBuilder prose = new StringBuilder();
            for (String line : lines) {
                String cleaned = line.trim().replaceAll("\\s+", " ");
                if (cleaned.isEmpty()) continue;
                if (cleaned.matches(SECTION_HEADING)) {
                    addBlock(blocks, prose);
                    pendingHeading = cleaned;
                } else {
                    if (pendingHeading != null) {
                        if (!prose.isEmpty()) addBlock(blocks, prose);
                        prose.append(pendingHeading).append('\n');
                        pendingHeading = null;
                    }
                    if (!prose.isEmpty() && prose.charAt(prose.length() - 1) != '\n') prose.append(' ');
                    prose.append(cleaned);
                }
            }
            addBlock(blocks, prose);
        }
        if (pendingHeading != null) blocks.add(pendingHeading);
        return blocks;
    }

    private List<String> splitOversizedBlock(String block) {
        List<String> tokens = tokens(block);
        if (tokens.size() <= maxTokens) return List.of(block);
        List<String> pieces = new ArrayList<>();
        int step = maxTokens - overlapTokens;
        for (int start = 0; start < tokens.size(); start += step) {
            int end = Math.min(tokens.size(), start + maxTokens);
            pieces.add(String.join(" ", tokens.subList(start, end)));
            if (end == tokens.size()) break;
        }
        return pieces;
    }

    private String overlapTail(String content, int count) {
        if (count == 0) return "";
        List<String> tokens = tokens(content);
        return String.join(" ", tokens.subList(Math.max(0, tokens.size() - count), tokens.size()));
    }

    private int tokenCount(String value) {
        return tokens(value).size();
    }

    private List<String> tokens(String value) {
        if (value.isBlank()) return List.of();
        return List.of(value.trim().split("\\s+"));
    }

    private void addBlock(List<String> blocks, StringBuilder value) {
        if (!value.isEmpty()) {
            blocks.add(value.toString());
            value.setLength(0);
        }
    }
}
