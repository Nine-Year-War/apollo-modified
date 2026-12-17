package org.apollo.net.codec.jaggrab;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.DefaultByteBufHolder;

/**
 * Represents a single JAGGRAB reponse.
 * @author Graham
 */
public final class JagGrabResponse extends DefaultByteBufHolder {

	/**
	 * Creates the response.
	 * @param fileData The file data.
	 */
	public JagGrabResponse(ByteBuf fileData) {
		super(fileData);
	}

	/**
	 * Gets the file data.
	 * @return The file data.
	 */
	public ByteBuf getFileData() {
		return content();
	}

	@Override
	public JagGrabResponse replace(ByteBuf content) {
		return new JagGrabResponse(content);
	}

}
