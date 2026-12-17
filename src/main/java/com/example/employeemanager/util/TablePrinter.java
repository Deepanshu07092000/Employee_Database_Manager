package com.example.employeemanager.util;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

/** Prints rows as a simple aligned text table. */
public final class TablePrinter {

    private TablePrinter() {
    }

    /**
     * @param out     destination
     * @param headers column titles
     * @param rows    rows of already formatted cell text (shorter rows are padded)
     */
    public static void print(PrintStream out, List<String> headers, List<List<String>> rows) {
        List<Integer> widths = new ArrayList<>();
        for (String header : headers) {
            widths.add(header.length());
        }
        for (List<String> row : rows) {
            for (int i = 0; i < headers.size(); i++) {
                String cell = i < row.size() && row.get(i) != null ? row.get(i) : "";
                widths.set(i, Math.max(widths.get(i), cell.length()));
            }
        }
        printLine(out, headers, widths);
        StringBuilder separator = new StringBuilder();
        for (int i = 0; i < widths.size(); i++) {
            separator.append(i == 0 ? "" : "-+-").append("-".repeat(widths.get(i)));
        }
        out.println(separator);
        for (List<String> row : rows) {
            printLine(out, row, widths);
        }
    }

    private static void printLine(PrintStream out, List<String> cells, List<Integer> widths) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < widths.size(); i++) {
            String cell = i < cells.size() && cells.get(i) != null ? cells.get(i) : "";
            line.append(i == 0 ? "" : " | ").append(String.format("%-" + widths.get(i) + "s", cell));
        }
        out.println(line);
    }
}
