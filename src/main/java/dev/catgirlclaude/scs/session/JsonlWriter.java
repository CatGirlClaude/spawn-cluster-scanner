package dev.catgirlclaude.scs.session;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Thread-safe UTF-8 JSONL writer that serializes each event onto a single line
 * and flushes immediately so client crashes do not lose recorded data.
 */
public final class JsonlWriter implements Closeable {
	private static final Logger LOGGER = LoggerFactory.getLogger("mobscanner");

	public static final Gson GSON = new GsonBuilder()
			.serializeNulls()
			.disableHtmlEscaping()
			.create();

	private final Path path;
	private final BufferedWriter writer;
	private boolean closed = false;

	public JsonlWriter(Path path) throws IOException {
		this.path = path;
		Path parent = path.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		this.writer = Files.newBufferedWriter(
				path,
				StandardCharsets.UTF_8,
				StandardOpenOption.CREATE,
				StandardOpenOption.TRUNCATE_EXISTING,
				StandardOpenOption.WRITE
		);
	}

	public Path getPath() {
		return path;
	}

	public static String toJsonLine(Object event) {
		return GSON.toJson(event);
	}

	public synchronized boolean writeEvent(Object event) {
		if (closed || event == null) {
			return false;
		}
		try {
			writer.write(toJsonLine(event));
			writer.newLine();
			writer.flush();
			return true;
		} catch (IOException e) {
			LOGGER.error("Failed to write MobScanner event to {}", path, e);
			return false;
		}
	}

	@Override
	public synchronized void close() {
		if (closed) {
			return;
		}
		closed = true;
		try {
			writer.flush();
		} catch (IOException e) {
			LOGGER.warn("Failed to flush MobScanner log {}", path, e);
		}
		try {
			writer.close();
		} catch (IOException e) {
			LOGGER.warn("Failed to close MobScanner log {}", path, e);
		}
	}
}
