package com.example.employeemanager.service;

import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.model.BatchResult;
import com.example.employeemanager.model.CommitMode;
import java.sql.BatchUpdateException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Generic engine for chunk-based JDBC batch processing with explicit commit control.
 *
 * <p>The input list is cut into chunks of {@code batchSize}; each chunk is sent with one {@code executeBatch()}.
 * What happens around the chunks depends on the {@link CommitMode}:
 * <ul>
 *   <li><b>PER_CHUNK</b> - {@code commit()} after each chunk. A failing chunk is rolled back and recorded, and
 *       processing continues with the next chunk. Result: partial success is possible.</li>
 *   <li><b>ALL_OR_NOTHING</b> - one {@code commit()} at the very end. A failing chunk triggers {@code rollback()} of
 *       <em>everything</em> done so far and the (translated) exception is thrown. Result: all rows or none.</li>
 * </ul>
 *
 * <p><b>PostgreSQL note:</b> once a statement fails inside a transaction, PostgreSQL marks the whole transaction as
 * aborted ("current transaction is aborted, commands ignored until end of transaction block"). The only way to continue
 * is {@code rollback()}, which is why a failed chunk is always rolled back before moving on.
 */
public class BatchProcessor {

    private static final Logger log = LoggerFactory.getLogger(BatchProcessor.class);

    /** Executes one chunk and returns the driver's update counts. */
    @FunctionalInterface
    public interface ChunkAction<T> {
        int[] apply(Connection connection, List<T> chunk) throws SQLException;
    }

    private final TransactionManager transactions;

    public BatchProcessor(TransactionManager transactions) {
        this.transactions = transactions;
    }

    /**
     * Processes all items in chunks.
     *
     * @param operation  name used in logs and in the result
     * @param items      items to process
     * @param batchSize  chunk size (at least 1)
     * @param commitMode commit strategy
     * @param action     executes one chunk
     * @return statistics about the run
     * @throws RuntimeException the translated failure when {@code ALL_OR_NOTHING} fails (nothing is committed then)
     */
    public <T> BatchResult process(String operation, List<T> items, int batchSize, CommitMode commitMode,
                                   ChunkAction<T> action) {
        Instant start = Instant.now();
        log.info("Batch '{}' started: items={}, batchSize={}, commitMode={}", operation, items.size(), batchSize, commitMode);

        BatchResult result = transactions.withConnection(operation, connection -> {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false); // we control commits ourselves
            try {
                return runChunks(operation, items, batchSize, commitMode, action, connection, start);
            } finally {
                restoreAutoCommit(connection, originalAutoCommit);
            }
        });

        log.info("Batch '{}' finished: succeeded={}, failed={}, chunksCommitted={}, chunksFailed={}, elapsedMs={}",
                operation, result.successfulItems(), result.failedItems(), result.chunksCommitted(),
                result.chunksFailed(), result.elapsed().toMillis());
        return result;
    }

    private <T> BatchResult runChunks(String operation, List<T> items, int batchSize, CommitMode mode,
                                      ChunkAction<T> action, Connection connection, Instant start) throws SQLException {
        int succeeded = 0;
        int failed = 0;
        long rowsAffected = 0;
        int chunksCommitted = 0;
        int chunksFailed = 0;
        int chunkNumber = 0;
        List<String> errors = new ArrayList<>();

        for (int from = 0; from < items.size(); from += batchSize) {
            int to = Math.min(from + batchSize, items.size());
            List<T> chunk = items.subList(from, to);
            chunkNumber++;
            try {
                int[] counts = action.apply(connection, chunk);
                succeeded += countSucceeded(counts);
                rowsAffected += sumRows(counts);
                if (mode == CommitMode.PER_CHUNK) {
                    connection.commit(); // this chunk is now permanent, whatever happens to later chunks
                    chunksCommitted++;
                    log.debug("Chunk {} committed ({} items)", chunkNumber, chunk.size());
                }
            } catch (SQLException e) {
                connection.rollback(); // required: the transaction is aborted after a failed statement
                String detail = describeFailure(e);
                log.warn("Chunk {} (items {}-{}) failed and was rolled back: {}", chunkNumber, from + 1, to, detail);
                if (mode == CommitMode.ALL_OR_NOTHING) {
                    log.warn("Batch '{}' aborted: ALL_OR_NOTHING mode rolled back every chunk", operation);
                    throw transactions.translate(operation, e);
                }
                chunksFailed++;
                failed += chunk.size();
                errors.add("Chunk " + chunkNumber + " (items " + (from + 1) + "-" + to + ") rolled back: " + detail);
            }
        }

        if (mode == CommitMode.ALL_OR_NOTHING) {
            connection.commit(); // single commit for the whole batch
            chunksCommitted = chunkNumber;
        }
        return new BatchResult(operation, mode, batchSize, items.size(), succeeded, failed, rowsAffected,
                chunksCommitted, chunksFailed, Duration.between(start, Instant.now()), List.copyOf(errors));
    }

    /** Statements that did not fail: counts >= 0 (rows affected) or SUCCESS_NO_INFO. */
    private static int countSucceeded(int[] counts) {
        int ok = 0;
        for (int c : counts) {
            if (c >= 0 || c == Statement.SUCCESS_NO_INFO) {
                ok++;
            }
        }
        return ok;
    }

    private static long sumRows(int[] counts) {
        long rows = 0;
        for (int c : counts) {
            rows += c >= 0 ? c : (c == Statement.SUCCESS_NO_INFO ? 1 : 0);
        }
        return rows;
    }

    private static String describeFailure(SQLException e) {
        String base = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage().lines().findFirst().orElse("");
        if (e instanceof BatchUpdateException batch) {
            int ok = countSucceeded(batch.getUpdateCounts() == null ? new int[0] : batch.getUpdateCounts());
            return base + " [BatchUpdateException, " + ok + " statement(s) had succeeded before the failure, SQLState="
                    + e.getSQLState() + "]";
        }
        return base + " [SQLState=" + e.getSQLState() + "]";
    }

    private static void restoreAutoCommit(Connection connection, boolean originalAutoCommit) {
        try {
            connection.setAutoCommit(originalAutoCommit);
        } catch (SQLException e) {
            log.warn("Could not restore auto-commit after batch processing", e);
        }
    }
}
