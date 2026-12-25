package com.terminalvelocitycabbage.engine.util;

public class StringUtils {

    /**
     * @param source The source String to test a value from
     * @param startDelimiter The String that starts the query bound
     * @param endDelimiter The String that ends the Query bound
     * @return The value between the start delimiter and the end delimiter after it, or null if there is none
     */
    public static String getStringBetween(String source, String startDelimiter, String endDelimiter) {
        int startIndex = source.indexOf(startDelimiter);
        if (startIndex < 0) return null;
        startIndex += startDelimiter.length();
        int endIndex = source.indexOf(endDelimiter, startIndex);
        return endIndex < 0 ? null : source.substring(startIndex, endIndex);
    }

}
