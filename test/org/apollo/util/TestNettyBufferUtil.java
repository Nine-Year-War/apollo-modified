package org.apollo.util;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/**
 * A test for the {@link NettyBufferUtil} class.
 * @author Graham
 */
public final class TestNettyBufferUtil {

	/**
	 * Test the {@link NettyBufferUtil#readString(ByteBuf)}
	 * method.
	 */
	@Test
	public void testReadString() {
		ByteBuf buf = Unpooled.buffer(6);
		buf.writeBytes(new byte[] { 'H', 'e', 'l', 'l', 'o', 10 });
		String str = NettyBufferUtil.readString(buf);
		assertEquals("Hello", str);

		buf = Unpooled.buffer(5);
		buf.writeBytes(new byte[] { 'W', 'o', 'r', 'l', 'd' });
		str = NettyBufferUtil.readString(buf);
		assertEquals("World", str);

		buf = Unpooled.buffer(3);
		buf.writeByte('!');
		buf.writeByte(10);
		buf.writeByte('.');

		str = NettyBufferUtil.readString(buf);
		assertEquals("!", str);

		str = NettyBufferUtil.readString(buf);
		assertEquals(".", str);
	}

}
