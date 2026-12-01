package org.histovis.userservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BatchUploadResponse {
    private int createdCount;
    private int skippedCount;
    private int errorCount;
    private List<RowResult> results;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RowResult {
        private int row;
        private String username;
        private String status;
        private String message;
    }
}
