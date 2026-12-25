package com.terminalvelocitycabbage.engine.debug;

import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.server.ServerBase;

public class Log {

	static LoggerSource source;
	static boolean warnedUser = false;

	private static boolean testAndFallback(String toPrint) {
		boolean cont = true;
		var clientBase = ClientBase.getInstance();
		var serverBase = ServerBase.getInstance();
		if (clientBase == null && serverBase == null) {
			if (!warnedUser) {
				System.out.println("[Logger] Printing with system out instead of with logger since sided entrypoint instance is null");
				warnedUser = true;
			}
			cont = false;
		}
		source = clientBase == null ? serverBase : clientBase;
		if (cont && source.getLogger() == null) {
			if (!warnedUser) {
				System.out.println("[Logger] Printing with system out instead of with logger since sided entrypoint instance is null");
				warnedUser = true;
			}
			cont = false;
		}
		if (!cont) {
			System.out.println(toPrint);
		}
		return cont;
	}

	public static void info(Object message) {
		if (testAndFallback(LogLevel.INFO.prefix + " " + message)) {
			source.getLogger().log(LogLevel.INFO, String.valueOf(message));
		}
	}

	public static void info(Object message, String additionalInfo) {
		if (testAndFallback(LogLevel.INFO.prefix + " " + message + " " + additionalInfo)) {
			source.getLogger().log(LogLevel.INFO, String.valueOf(message), additionalInfo);
		}
	}

	public static void warn(Object message) {
		if (testAndFallback(LogLevel.WARN.prefix + " " + message)) {
			source.getLogger().log(LogLevel.WARN, String.valueOf(message));
		}
	}

	public static void warn(Object message, String additionalInfo) {
		if (testAndFallback(LogLevel.WARN.prefix + " " + message + " " + additionalInfo)) {
			source.getLogger().log(LogLevel.WARN, String.valueOf(message), additionalInfo);
		}
	}

	public static void error(Object message) {
		if (testAndFallback(LogLevel.ERROR.prefix + " " + message)) {
			source.getLogger().log(LogLevel.ERROR, String.valueOf(message));
		}
	}

	public static void error(Object message, String additionalInfo) {
		if (testAndFallback(LogLevel.ERROR.prefix + " " + message + " " + additionalInfo)) {
			source.getLogger().log(LogLevel.ERROR, String.valueOf(message), additionalInfo);
		}
	}

	public static void debug(Object message) {
		if (testAndFallback(LogLevel.DEBUG.prefix + " " + message)) {
			source.getLogger().log(LogLevel.DEBUG, String.valueOf(message));
		}
	}

	public static void debug(Object message, String additionalInfo) {
		if (testAndFallback(LogLevel.DEBUG.prefix + " " + message + " " + additionalInfo)) {
			source.getLogger().log(LogLevel.DEBUG, String.valueOf(message), additionalInfo);
		}
	}

	public static void crash(String message) {
		crash(message, new RuntimeException(message));
	}

	public static void crash(Object message, Throwable throwable) {
		crash(throwable.getMessage(), message, throwable);
	}

	public static void crash(String title, Object message, Throwable throwable) {
		if (testAndFallback(LogLevel.DEBUG.prefix + " " + title + " " + message)) {
			source.getLogger().log(LogLevel.CRASH, title, throwable);
			source.getLogger().logSystemInfo();
		}
		throw new RuntimeException(String.valueOf(message), throwable);
	}

	public static void crash(String title, Object message, String additionalInfo, Throwable throwable) {
		if (testAndFallback(LogLevel.DEBUG.prefix + " " + title + " " + message + " " + additionalInfo)) {
			source.getLogger().log(LogLevel.CRASH, title, additionalInfo, throwable);
			source.getLogger().logSystemInfo();
		}
		throw new RuntimeException(String.valueOf(message), throwable);
	}

	/**
	 * Logs what ended a thread, as the default handler of every thread (see MainEntrypoint). Unlike crash, it throws nothing
	 */
	public static void uncaught(Thread thread, Throwable throwable) {
		var title = "Uncaught exception in thread " + thread.getName();
		if (testAndFallback(LogLevel.CRASH.prefix + " " + title)) {
			source.getLogger().log(LogLevel.CRASH, title, throwable);
			source.getLogger().logSystemInfo();
		} else {
			throwable.printStackTrace();
		}
	}

	public static void close() {
		source.getLogger().close();
	}
}
