package org.apollo.util.xml;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.Deque;

import javax.xml.XMLConstants;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

/**
 * A simple XML parser which uses the internal {@link org.xml.sax} API to
 * create a tree of {@link XmlNode} objects.
 * @author Graham
 */
public final class XmlParser {

	/**
	 * A class which handles SAX events.
	 * @author Graham
	 */
	private final class XmlHandler extends DefaultHandler {

		@Override
		public void startElement(String uri, String localName, String qName, Attributes attributes) throws SAXException {
			endText();
			XmlNode next = new XmlNode(localName);

			if (rootNode == null) {
				rootNode = currentNode = next;
			} else {
				currentNode.addChild(next);
				nodeStack.push(currentNode);
				currentNode = next;
			}

			if (attributes != null) {
				int attributeCount = attributes.getLength();
				for (int i = 0; i < attributeCount; i++) {
					String attribLocalName = attributes.getLocalName(i);
					currentNode.setAttribute(attribLocalName, attributes.getValue(i));
				}
			}
		}

		@Override
		public void endElement(String uri, String localName, String qName) throws SAXException {
			endText();
			if (!nodeStack.isEmpty()) {
				currentNode = nodeStack.pop();
			}
		}

		@Override
		public void characters(char[] ch, int start, int length) throws SAXException {
			// one piece of text can arrive in several parts
			text.append(ch, start, length);
		}

		/**
		 * Gives the text up to a tag, if there is any, to the current node.
		 */
		private void endText() {
			if (!text.isEmpty()) {
				currentNode.setValue(text.toString());
				text.setLength(0);
			}
		}

	}

	/**
	 * The {@link XMLReader} backing this {@link XmlParser}.
	 */
	private final XMLReader xmlReader;

	/**
	 * The SAX event handler.
	 */
	private final XmlHandler eventHandler;

	/**
	 * The current root node.
	 */
	private XmlNode rootNode;

	/**
	 * The current node.
	 */
	private XmlNode currentNode;

	/**
	 * The text read since the last tag.
	 */
	private final StringBuilder text = new StringBuilder();

	/**
	 * The stack of nodes, which is used when traversing the document and going
	 * through child nodes.
	 */
	private final Deque<XmlNode> nodeStack = new ArrayDeque<>();

	/**
	 * Creates a new xml parser.
	 * @throws SAXException if a SAX error occurs.
	 */
	public XmlParser() throws SAXException {
		xmlReader = createXmlReader();
		eventHandler = this.new XmlHandler();
		init();
	}

	/**
	 * Creates a namespace-aware {@link XMLReader} with secure processing
	 * enabled and external entity resolution disabled.
	 * @return The {@link XMLReader}.
	 * @throws SAXException if the reader could not be created.
	 */
	private static XMLReader createXmlReader() throws SAXException {
		try {
			SAXParserFactory factory = SAXParserFactory.newInstance();
			factory.setNamespaceAware(true);
			factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
			factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
			factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
			return factory.newSAXParser().getXMLReader();
		} catch (ParserConfigurationException e) {
			throw new SAXException("could not configure the XML parser", e);
		}
	}

	/**
	 * Initialises this parser.
	 */
	private void init() {
		xmlReader.setContentHandler(eventHandler);
		xmlReader.setDTDHandler(eventHandler);
		xmlReader.setEntityResolver(eventHandler);
		xmlReader.setErrorHandler(eventHandler);
	}

	/**
	 * Parses XML data from the given {@link InputStream}.
	 * @param is The {@link InputStream}.
	 * @return The root {@link XmlNode}.
	 * @throws IOException if an I/O error occurs.
	 * @throws SAXException if a SAX error occurs.
	 */
	public XmlNode parse(InputStream is) throws IOException, SAXException {
		synchronized (this) {
			return parse(new InputSource(is));
		}
	}

	/**
	 * Parses XML data from the given {@link Reader}.
	 * @param reader The {@link Reader}.
	 * @return The root {@link XmlNode}.
	 * @throws IOException if an I/O error occurs.
	 * @throws SAXException if a SAX error occurs.
	 */
	public XmlNode parse(Reader reader) throws IOException, SAXException {
		synchronized (this) {
			return parse(new InputSource(reader));
		}
	}

	/**
	 * Parses XML data from the {@link InputSource}.
	 * @param source The {@link InputSource}.
	 * @return The root {@link XmlNode}.
	 * @throws IOException if an I/O error occurs.
	 * @throws SAXException if a SAX error occurs.
	 */
	private XmlNode parse(InputSource source) throws IOException, SAXException {
		rootNode = null;
		currentNode = null;
		nodeStack.clear();
		text.setLength(0);
		xmlReader.parse(source);
		if (rootNode == null) {
			throw new SAXException("no root element!");
		}
		return rootNode;
	}

}
