package com.example.employeemanager.presentation;

import com.example.employeemanager.exception.InvalidEmployeeDataException;
import java.io.InputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.NoSuchElementException;
import java.util.Scanner;

/** Reads and parses typed user input with prompts, defaults and friendly error messages. */
public class ConsoleInput {

    /** Thrown when standard input is closed (Ctrl+D / Ctrl+Z or end of piped input). */
    public static class EndOfInputException extends RuntimeException {

    private static final long serialVersionUID = 1L;
        public EndOfInputException() {
            super("End of input");
        }
    }

    private final Scanner scanner;
    private final PrintStream out;

    public ConsoleInput(InputStream in, PrintStream out) {
        this.scanner = new Scanner(in);
        this.out = out;
    }

    /** @return the trimmed line; never {@code null} */
    public String readLine(String prompt) {
        out.print(prompt);
        out.flush();
        try {
            return scanner.nextLine().trim();
        } catch (NoSuchElementException e) {
            throw new EndOfInputException();
        }
    }

    /** @return the typed text, or {@code defaultValue} if the user just pressed Enter */
    public String readString(String prompt, String defaultValue) {
        String line = readLine(defaultValue == null ? prompt : prompt + " [" + defaultValue + "]: ");
        return line.isEmpty() && defaultValue != null ? defaultValue : line;
    }

    public int readInt(String prompt, Integer defaultValue) {
        String line = readLine(defaultValue == null ? prompt : prompt + " [" + defaultValue + "]: ");
        if (line.isEmpty() && defaultValue != null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(line);
        } catch (NumberFormatException e) {
            throw new InvalidEmployeeDataException("'" + line + "' is not a valid whole number");
        }
    }

    public long readLong(String prompt) {
        String line = readLine(prompt);
        try {
            return Long.parseLong(line);
        } catch (NumberFormatException e) {
            throw new InvalidEmployeeDataException("'" + line + "' is not a valid whole number");
        }
    }

    public BigDecimal readDecimal(String prompt, BigDecimal defaultValue) {
        String line = readLine(defaultValue == null ? prompt : prompt + " [" + defaultValue.toPlainString() + "]: ");
        if (line.isEmpty() && defaultValue != null) {
            return defaultValue;
        }
        try {
            return new BigDecimal(line);
        } catch (NumberFormatException e) {
            throw new InvalidEmployeeDataException("'" + line + "' is not a valid number");
        }
    }

    public LocalDate readDate(String prompt, LocalDate defaultValue) {
        String line = readLine(defaultValue == null ? prompt : prompt + " [" + defaultValue + "]: ");
        if (line.isEmpty() && defaultValue != null) {
            return defaultValue;
        }
        try {
            return LocalDate.parse(line);
        } catch (DateTimeParseException e) {
            throw new InvalidEmployeeDataException("'" + line + "' is not a valid date; use yyyy-MM-dd");
        }
    }

    public boolean readYesNo(String prompt, boolean defaultValue) {
        String line = readLine(prompt + (defaultValue ? " [Y/n]: " : " [y/N]: ")).toLowerCase();
        if (line.isEmpty()) {
            return defaultValue;
        }
        return line.startsWith("y");
    }
}
