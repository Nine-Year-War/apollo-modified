package org.apollo.update;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import org.apollo.fs.IndexedFileSystem;
import org.apollo.update.resource.CombinedResourceProvider;
import org.apollo.update.resource.HypertextResourceProvider;
import org.apollo.update.resource.ResourceProvider;
import org.apollo.update.resource.VirtualResourceProvider;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpRequest;
import io.netty.handler.codec.http.HttpResponseStatus;

/**
 * A worker which services HTTP requests.
 * @author Graham
 */
public final class HttpRequestWorker extends RequestWorker<HttpRequest, ResourceProvider> {

	/**
	 * The value of the server header.
	 */
	private static final String SERVER_IDENTIFIER = "JAGeX/3.1";

	/**
	 * The directory with web files.
	 */
	private static final File WWW_DIRECTORY = new File("./data/www/");

	/**
	 * The default character set.
	 */
	private static final Charset CHARACTER_SET = StandardCharsets.ISO_8859_1;

	/**
	 * Creates the HTTP request worker.
	 * @param dispatcher The dispatcher.
	 * @param fs The file system.
	 */
	public HttpRequestWorker(UpdateDispatcher dispatcher, IndexedFileSystem fs) {
		super(dispatcher, new CombinedResourceProvider(new VirtualResourceProvider(fs), new HypertextResourceProvider(WWW_DIRECTORY)));
	}

	@Override
	protected ChannelRequest<HttpRequest> nextRequest(UpdateDispatcher dispatcher) throws InterruptedException {
		return dispatcher.nextHttpRequest();
	}

	@Override
	protected void service(ResourceProvider provider, Channel channel, HttpRequest request) throws IOException {
		String path = request.uri();
		ByteBuffer buf = provider.get(path);

		ByteBuf wrappedBuf;
		HttpResponseStatus status = HttpResponseStatus.OK;

		String mimeType = getMimeType(path);

		if (buf == null) {
			status = HttpResponseStatus.NOT_FOUND;
			wrappedBuf = createErrorPage(status, "The page you requested could not be found.");
			mimeType = "text/html";
		} else {
			wrappedBuf = Unpooled.wrappedBuffer(buf);
		}

		FullHttpResponse resp = new DefaultFullHttpResponse(request.protocolVersion(), status, wrappedBuf);

		HttpHeaders headers = resp.headers();
		headers.set(HttpHeaderNames.DATE, new Date());
		headers.set(HttpHeaderNames.SERVER, SERVER_IDENTIFIER);
		headers.set(HttpHeaderNames.CONTENT_TYPE, mimeType + "; charset=" + CHARACTER_SET.name());
		headers.set(HttpHeaderNames.CACHE_CONTROL, HttpHeaderValues.NO_CACHE);
		headers.set(HttpHeaderNames.PRAGMA, HttpHeaderValues.NO_CACHE);
		headers.set(HttpHeaderNames.EXPIRES, new Date(0));
		headers.set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
		headers.set(HttpHeaderNames.CONTENT_LENGTH, wrappedBuf.readableBytes());

		channel.writeAndFlush(resp).addListener(ChannelFutureListener.CLOSE);
	}

	/**
	 * Gets the MIME type of a file by its name.
	 * @param name The file name.
	 * @return The MIME type.
	 */
	private String getMimeType(String name) {
		if (name.endsWith("/")) {
			name = name.concat("index.html");
		}
		if (name.endsWith(".htm") || name.endsWith(".html")) {
			return "text/html";
		} else if (name.endsWith(".css")) {
			return "text/css";
		} else if (name.endsWith(".js")) {
			return "text/javascript";
		} else if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
			return "image/jpeg";
		} else if (name.endsWith(".gif")) {
			return "image/gif";
		} else if (name.endsWith(".png")) {
			return "image/png";
		} else if (name.endsWith(".txt")) {
			return "text/plain";
		}
		return "application/octet-stream";
	}

	/**
	 * Creates an error page.
	 * @param status The HTTP status.
	 * @param description The error description.
	 * @return The error page as a buffer.
	 */
	private ByteBuf createErrorPage(HttpResponseStatus status, String description) {
		String title = status.code() + " " + status.reasonPhrase();

		StringBuilder bldr = new StringBuilder();

		bldr.append("<!DOCTYPE html><html><head><title>");
		bldr.append(title);
		bldr.append("</title></head><body><h1>");
		bldr.append(title);
		bldr.append("</h1><p>");
		bldr.append(description);
		bldr.append("</p><hr /><address>");
		bldr.append(SERVER_IDENTIFIER);
		bldr.append(" Server</address></body></html>");

		return Unpooled.copiedBuffer(bldr, CHARACTER_SET);
	}

}
