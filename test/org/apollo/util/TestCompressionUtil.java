package org.apollo.util;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * A test for the {@link CompressionUtil} class.
 * @author Graham
 */
public class TestCompressionUtil {

	/**
	 * Tests the {@link CompressionUtil#gzip(byte[])} and
	 * {@link CompressionUtil#ungzip(byte[], byte[])} methods.
	 * @throws IOException if an I/O error occurs.
	 */
	@Test
	public void testGzip() throws IOException {
		String str = "Hello, World!";
		byte[] data = str.getBytes(StandardCharsets.UTF_8);
		byte[] compressed = CompressionUtil.gzip(data);
		CompressionUtil.ungzip(compressed, data);
		assertEquals(str, new String(data, StandardCharsets.UTF_8));
	}

	/**
	 * Tests the {@link CompressionUtil#bzip2(byte[])} and
	 * {@link CompressionUtil#unbzip2(byte[], byte[])} methods.
	 * @throws IOException if an I/O error occurs.
	 */
	@Test
	public void testBzip2() throws IOException {
		String str = "Hello, World!";
		byte[] data = str.getBytes(StandardCharsets.UTF_8);
		byte[] compressed = CompressionUtil.bzip2(data);
		CompressionUtil.unbzip2(compressed, data);
		assertEquals(str, new String(data, StandardCharsets.UTF_8));
	}

}
