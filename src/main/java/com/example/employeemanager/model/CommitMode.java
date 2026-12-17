package com.example.employeemanager.model;

/**
 * Controls when a batch operation commits.
 *
 * <ul>
 *   <li>{@link #PER_CHUNK}: commit after every chunk. A failure only loses the failing chunk; earlier chunks stay
 *       committed. Shorter transactions, less lock time and memory, but the overall result is only partial.</li>
 *   <li>{@link #ALL_OR_NOTHING}: one transaction for the whole batch. Any failure rolls back everything, so the
 *       data is either completely loaded or untouched, at the cost of one long transaction.</li>
 * </ul>
 */
public enum CommitMode {
    PER_CHUNK,
    ALL_OR_NOTHING
}
