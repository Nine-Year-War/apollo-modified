package org.apollo.util;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;

/**
 * A utility class for performing compression/uncompression.
 * @author Graham
 */
public final class CompressionUtil {

	/**
	 * Ungzips the compressed array and places the results into the uncompressed array.
	 * @param compressed The compressed array.
	 * @param uncompressed The uncompressed array.
	 * @throws IOException if an I/O error occurs.
	 */
	public static void ungzip(byte[] compressed, byte[] uncompressed) throws IOException {
		try (DataInputStream is = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(compressed)))) {
			is.readFully(uncompressed);
		}
	}

	/**
	 * Ungzips the compressed array, whatever its uncompressed size.
	 * @param compressed The compressed array.
	 * @return The uncompressed array.
	 * @throws IOException If an I/O error occurs.
	 */
	public static byte[] ungzip(byte[] compressed) throws IOException {
		try (GZIPInputStream is = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
			return is.readAllBytes();
		}
	}

	/**
	 * Unbzip2s the compressed array and places the result into the uncompressed array.
	 * @param compressed The compressed array.
	 * @param uncompressed The uncompressed array.
	 * @throws IOException if an I/O error occurs.
	 */
	public static void unbzip2(byte[] compressed, byte[] uncompressed) throws IOException {
		byte[] newCompressed = new byte[compressed.length + 4];
		newCompressed[0] = 'B';
		newCompressed[1] = 'Z';
		newCompressed[2] = 'h';
		newCompressed[3] = '1';
		System.arraycopy(compressed, 0, newCompressed, 4, compressed.length);

		try (DataInputStream is = new DataInputStream(new BZip2CompressorInputStream(new ByteArrayInputStream(newCompressed)))) {
			is.readFully(uncompressed);
		}
	}

	/**
	 * Gzips the specified array.
	 * @param bytes The uncompressed array.
	 * @return The compressed array.
	 * @throws IOException if an I/O error occurs.
	 */
	public static byte[] gzip(byte[] bytes) throws IOException {
		ByteArrayOutputStream bout = new ByteArrayOutputStream();
		try (DeflaterOutputStream os = new GZIPOutputStream(bout)) {
			os.write(bytes);
		}
		return bout.toByteArray();
	}

	/**
	 * Bzip2s the specified array.
	 * @param bytes The uncompressed array.
	 * @return The compressed array.
	 * @throws IOException if an I/O error occurs.
	 */
	public static byte[] bzip2(byte[] bytes) throws IOException {
		ByteArrayOutputStream bout = new ByteArrayOutputStream();
		// Closing the stream finishes it; calling finish() first and then
		// close() fails in commons-compress 1.28.
		try (BZip2CompressorOutputStream os = new BZip2CompressorOutputStream(bout, 1)) {
			os.write(bytes);
		}
		// Strip the "BZh1" header, which the client does not expect.
		byte[] compressed = bout.toByteArray();
		return Arrays.copyOfRange(compressed, 4, compressed.length);
	}

	/**
	 * Default private constructor to prevent instantiation.
	 */
	private CompressionUtil() {

	}

}
