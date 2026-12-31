package org.fribok.bookkeeping.service.spreadsheet;

/** A nonblank Excel row, with its source row number and any parsing error. */
public record SpreadsheetRow<T>(int line, String number, String label, T value, String error) {}
