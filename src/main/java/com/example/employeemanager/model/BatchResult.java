package com.example.employeemanager.model;

import java.time.Duration;
import java.util.List;

/**
 * Outcome of a chunked batch operation.
 *
 * @param operation       human readable operation name
 * @param commitMode      commit strategy that was used
 * @param batchSize       configured chunk size
 * @param totalItems      number of items submitted
 * @param successfulItems number of items whose statements executed successfully
 * @param failedItems     number of items that were rolled back or not executed
 * @param rowsAffected    sum of the update counts reported by the driver
 * @param chunksCommitted number of chunks that were committed (for ALL_OR_NOTHING: all or none)
 * @param chunksFailed    number of chunks that failed and were rolled back
 * @param elapsed         wall-clock duration
 * @param errors          one message per failed chunk
 */
public record BatchResult(
        String operation,
        CommitMode commitMode,
        int batchSize,
        int totalItems,
        int successfulItems,
        int failedItems,
        long rowsAffected,
        int chunksCommitted,
        int chunksFailed,
        Duration elapsed,
        List<String> errors) {

    /** @return multi-line, human readable summary for the console */
    public String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("%s%n", operation));
        sb.append(String.format("  Commit mode      : %s%n", commitMode));
        sb.append(String.format("  Batch size       : %d%n", batchSize));
        sb.append(String.format("  Items submitted  : %d%n", totalItems));
        sb.append(String.format("  Items succeeded  : %d%n", successfulItems));
        sb.append(String.format("  Items failed     : %d%n", failedItems));
        sb.append(String.format("  Rows affected    : %d%n", rowsAffected));
        sb.append(String.format("  Chunks committed : %d%n", chunksCommitted));
        sb.append(String.format("  Chunks failed    : %d%n", chunksFailed));
        sb.append(String.format("  Elapsed          : %d ms", elapsed.toMillis()));
        for (String error : errors) {
            sb.append(String.format("%n  ! %s", error));
        }
        return sb.toString();
    }
}
