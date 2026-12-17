package com.example.employeemanager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.employeemanager.exception.DatabaseExceptionTranslator;
import com.example.employeemanager.exception.DuplicateEmployeeException;
import com.example.employeemanager.jdbc.TransactionManager;
import com.example.employeemanager.model.BatchResult;
import com.example.employeemanager.model.CommitMode;
import java.sql.BatchUpdateException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BatchProcessorTest {

    private Connection connection;
    private BatchProcessor processor;

    @BeforeEach
    void setUp() throws SQLException {
        DataSource dataSource = mock(DataSource.class);
        connection = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        processor = new BatchProcessor(new TransactionManager(dataSource, new DatabaseExceptionTranslator()));
    }

    private static List<Integer> items(int n) {
        return IntStream.rangeClosed(1, n).boxed().toList();
    }

    private static int[] ok(int n) {
        int[] counts = new int[n];
        java.util.Arrays.fill(counts, 1);
        return counts;
    }

    @Test
    void splitsItemsIntoChunksAndCommitsEachChunk() throws SQLException {
        List<Integer> chunkSizes = new ArrayList<>();
        BatchResult result = processor.process("test", items(25), 10, CommitMode.PER_CHUNK, (c, chunk) -> {
            chunkSizes.add(chunk.size());
            return ok(chunk.size());
        });

        assertEquals(List.of(10, 10, 5), chunkSizes);
        assertEquals(25, result.successfulItems());
        assertEquals(0, result.failedItems());
        assertEquals(3, result.chunksCommitted());
        verify(connection, times(3)).commit();
        verify(connection, never()).rollback();
    }

    @Test
    void perChunkModeRollsBackOnlyTheFailingChunkAndContinues() throws SQLException {
        int[] call = {0};
        BatchResult result = processor.process("test", items(30), 10, CommitMode.PER_CHUNK, (c, chunk) -> {
            if (++call[0] == 2) {
                throw new BatchUpdateException("duplicate key", "23505", new int[] {1, 1, -3});
            }
            return ok(chunk.size());
        });

        assertEquals(20, result.successfulItems());
        assertEquals(10, result.failedItems());
        assertEquals(2, result.chunksCommitted());
        assertEquals(1, result.chunksFailed());
        assertEquals(1, result.errors().size());
        assertTrue(result.errors().get(0).contains("Chunk 2"));
        verify(connection, times(2)).commit();
        verify(connection, times(1)).rollback();
    }

    @Test
    void allOrNothingCommitsOnceAtTheEnd() throws SQLException {
        BatchResult result = processor.process("test", items(25), 10, CommitMode.ALL_OR_NOTHING,
                (c, chunk) -> ok(chunk.size()));
        assertEquals(25, result.successfulItems());
        verify(connection, times(1)).commit();
    }

    @Test
    void allOrNothingRollsBackEverythingAndThrowsOnFailure() throws SQLException {
        int[] call = {0};
        assertThrows(DuplicateEmployeeException.class, () ->
                processor.process("test", items(30), 10, CommitMode.ALL_OR_NOTHING, (c, chunk) -> {
                    if (++call[0] == 3) {
                        throw new BatchUpdateException("duplicate key email", "23505", new int[0]);
                    }
                    return ok(chunk.size());
                }));
        verify(connection, never()).commit();
        verify(connection, times(1)).rollback();
        assertEquals(3, call[0], "chunks 1 and 2 were executed but are rolled back with chunk 3");
    }

    @Test
    void restoresAutoCommitAndReturnsConnection() throws SQLException {
        processor.process("test", items(3), 10, CommitMode.PER_CHUNK, (c, chunk) -> ok(chunk.size()));
        verify(connection).setAutoCommit(false);
        verify(connection).setAutoCommit(true);
        verify(connection).close();
    }
}
