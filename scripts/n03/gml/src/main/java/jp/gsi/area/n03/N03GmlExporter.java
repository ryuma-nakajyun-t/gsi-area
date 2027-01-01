package jp.gsi.area.n03;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringTokenizer;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathFactory;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Converts a KSJ N03 GML dataset into MySQL-ready TSV rows.
 *
 * <p>
 * Geometry definitions are streamed from the XML file and resolved into
 * WKB polygons. Feature attributes and boundary references are extracted
 * with XPath, without loading the complete dataset into memory.
 *
 * <p>
 * Run with Java 21 source-file mode and provide {@code --input} and
 * {@code --output} paths. An optional {@code --max-rows} limit is intended
 * for sample validation.
 */
public final class N03GmlExporter {
    private static final String GML_NS = "http://www.opengis.net/gml/3.2";

    private static final String XLINK_NS = "http://www.w3.org/1999/xlink";

    private static final String XMLNS_NS = XMLConstants.XMLNS_ATTRIBUTE_NS_URI;

    private final Map<String, Curve> curves = new HashMap<>();

    private final Map<String, Surface> surfaces = new HashMap<>();
    private final List<XPathExpression> fieldExpressions = new ArrayList<>();
    private final XPathExpression boundsExpression;
    private final DocumentBuilder documentBuilder;
    private long aliasReferences;

    /**
     * インスタンスを初期化する。
     */
    private N03GmlExporter() throws Exception {
        DocumentBuilderFactory documentFactory = DocumentBuilderFactory.newInstance();
        documentFactory.setNamespaceAware(true);
        documentFactory.setFeature(
                "http://apache.org/xml/features/disallow-doctype-decl", true);
        documentFactory.setFeature(
                "http://xml.org/sax/features/external-general-entities", false);
        documentFactory.setFeature(
                "http://xml.org/sax/features/external-parameter-entities", false);
        documentBuilder = documentFactory.newDocumentBuilder();

        XPath xpath = XPathFactory.newInstance().newXPath();
        String[] fields = {
                "prefectureName",
                "subPrefectureName",
                "districtName",
                "municipalityName",
                "wardName",
                "administrativeAreaCode"
        };
        for (String field : fields) {
            fieldExpressions.add(xpath.compile(
                    "string(/*[local-name()='AdministrativeBoundary']"
                            + "/*[local-name()='" + field + "'])"));
        }
        boundsExpression = xpath.compile(
                "/*[local-name()='AdministrativeBoundary']"
                        + "/*[local-name()='bounds']/@*[local-name()='href']");
    }

    private static final class Curve {
        final List<double[]> segments = new ArrayList<>();
    }

    private static final class RingRef {
        final boolean interior;
        final List<String> curveIds = new ArrayList<>();

        /**
         * インスタンスを初期化する。
         */
        RingRef(boolean interior) {
            this.interior = interior;
        }
    }

    private static final class PolygonRef {
        final List<RingRef> rings = new ArrayList<>();
    }

    private static final class Surface {
        final List<PolygonRef> polygons = new ArrayList<>();
    }

    private static final class Options {
        Path input;
        Path output;
        long maxRows = Long.MAX_VALUE;
    }

    /**
     * 入力データを解析する。
     */
    private static Options parseArguments(String[] args) {
        Options options = new Options();
        for (int i = 0; i < args.length; i++) {
            String option = args[i];
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException("Missing value for " + option);
            }
            String value = args[++i];
            switch (option) {
                case "--input":
                    options.input = Paths.get(value);
                    break;
                case "--output":
                    options.output = Paths.get(value);
                    break;
                case "--max-rows":
                    options.maxRows = Long.parseLong(value);
                    if (options.maxRows < 1) {
                        throw new IllegalArgumentException(
                                "--max-rows must be at least 1");
                    }
                    break;
                default:
                    throw new IllegalArgumentException(
                            "Unknown option: " + option);
            }
        }
        if (options.input == null || options.output == null) {
            throw new IllegalArgumentException(
                    "Usage: N03GmlExporter --input file.xml "
                            + "--output file.tsv [--max-rows count]");
        }
        return options;
    }

    /**
     * 指定処理を実行する。
     */
    private static String attribute(
            XMLStreamReader reader, String namespace, String name) {
        return reader.getAttributeValue(namespace, name);
    }

    /**
     * 指定処理を実行する。
     */
    private static void skipElement(XMLStreamReader reader) throws Exception {
        int depth = 1;
        while (depth > 0 && reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                depth++;
            } else if (event == XMLStreamConstants.END_ELEMENT) {
                depth--;
            }
        }
        if (depth != 0) {
            throw new IOException("Unexpected end of XML element.");
        }
    }

    /**
     * 入力データを解析する。
     */
    private static double[] parseCoordinates(String text) {
        StringTokenizer tokens = new StringTokenizer(text);
        int count = tokens.countTokens();
        if (count < 8 || count % 2 != 0) {
            throw new IllegalArgumentException(
                    "A GML posList must contain at least four coordinate pairs.");
        }
        double[] coordinates = new double[count];
        for (int i = 0; i < count; i++) {
            coordinates[i] = Double.parseDouble(tokens.nextToken());
        }
        return coordinates;
    }

    /**
     * 入力データを読み込む。
     */
    private void readCurve(XMLStreamReader reader) throws Exception {
        String id = attribute(reader, GML_NS, "id");
        if (id == null || id.isEmpty()) {
            throw new IOException("A GML Curve is missing gml:id.");
        }
        Curve curve = new Curve();
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && "posList".equals(reader.getLocalName())) {
                curve.segments.add(parseCoordinates(reader.getElementText()));
            } else if (event == XMLStreamConstants.END_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && "Curve".equals(reader.getLocalName())) {
                break;
            }
        }
        if (curve.segments.isEmpty()) {
            throw new IOException("GML Curve has no gml:posList: " + id);
        }
        if (curves.put(id, curve) != null) {
            throw new IOException("Duplicate GML curve identifier: " + id);
        }
    }

    /**
     * 入力データを読み込む。
     */
    private static RingRef readRing(
            XMLStreamReader reader, boolean interior) throws Exception {
        RingRef ring = new RingRef(interior);
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && ("curveMember".equals(reader.getLocalName())
                            || "curveMembers".equals(reader.getLocalName()))) {
                String href = attribute(reader, XLINK_NS, "href");
                if (href != null && !href.isEmpty()) {
                    ring.curveIds.add(href);
                    /**
                     * 指定処理を実行する。
                     */
                    skipElement(reader);
                }
            } else if (event == XMLStreamConstants.END_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && "Ring".equals(reader.getLocalName())) {
                break;
            }
        }
        if (ring.curveIds.isEmpty()) {
            throw new IOException("A GML Ring has no curveMember reference.");
        }
        return ring;
    }

    /**
     * 入力データを読み込む。
     */
    private static List<RingRef> readRingContainer(
            XMLStreamReader reader, boolean interior) throws Exception {
        List<RingRef> rings = new ArrayList<>();
        String containerName = reader.getLocalName();
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && "Ring".equals(reader.getLocalName())) {
                rings.add(readRing(reader, interior));
            } else if (event == XMLStreamConstants.END_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && containerName.equals(reader.getLocalName())) {
                break;
            }
        }
        if (rings.isEmpty()) {
            throw new IOException("GML " + containerName + " has no Ring.");
        }
        return rings;
    }

    /**
     * 入力データを読み込む。
     */
    private static PolygonRef readPolygonPatch(
            XMLStreamReader reader) throws Exception {
        PolygonRef polygon = new PolygonRef();
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && "exterior".equals(reader.getLocalName())) {
                polygon.rings.addAll(readRingContainer(reader, false));
            } else if (event == XMLStreamConstants.START_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && "interior".equals(reader.getLocalName())) {
                polygon.rings.addAll(readRingContainer(reader, true));
            } else if (event == XMLStreamConstants.END_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && "PolygonPatch".equals(reader.getLocalName())) {
                break;
            }
        }
        if (polygon.rings.isEmpty() || polygon.rings.get(0).interior) {
            throw new IOException(
                    "GML PolygonPatch must start with an exterior ring.");
        }
        return polygon;
    }

    /**
     * 入力データを読み込む。
     */
    private void readSurface(XMLStreamReader reader) throws Exception {
        String id = attribute(reader, GML_NS, "id");
        if (id == null || id.isEmpty()) {
            throw new IOException("A GML Surface is missing gml:id.");
        }
        Surface surface = new Surface();
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && "PolygonPatch".equals(reader.getLocalName())) {
                surface.polygons.add(readPolygonPatch(reader));
            } else if (event == XMLStreamConstants.END_ELEMENT
                    && GML_NS.equals(reader.getNamespaceURI())
                    && "Surface".equals(reader.getLocalName())) {
                break;
            }
        }
        if (surface.polygons.isEmpty()) {
            throw new IOException("GML Surface has no PolygonPatch: " + id);
        }
        if (surfaces.put(id, surface) != null) {
            throw new IOException("Duplicate GML surface identifier: " + id);
        }
    }

    /**
     * 対象データを生成する。
     */
    private Element createElement(XMLStreamReader reader, Document document) {
        String prefix = reader.getPrefix();
        String qualifiedName = prefix == null || prefix.isEmpty()
                ? reader.getLocalName()
                : prefix + ":" + reader.getLocalName();
        String namespace = reader.getNamespaceURI();
        Element element = document.createElementNS(
                namespace == null || namespace.isEmpty() ? null : namespace,
                qualifiedName);
        for (int i = 0; i < reader.getNamespaceCount(); i++) {
            String namespacePrefix = reader.getNamespacePrefix(i);
            String name = namespacePrefix == null || namespacePrefix.isEmpty()
                    ? "xmlns"
                    : "xmlns:" + namespacePrefix;
            element.setAttributeNS(
                    XMLNS_NS, name, reader.getNamespaceURI(i));
        }
        for (int i = 0; i < reader.getAttributeCount(); i++) {
            String attributePrefix = reader.getAttributePrefix(i);
            String name = attributePrefix == null || attributePrefix.isEmpty()
                    ? reader.getAttributeLocalName(i)
                    : attributePrefix + ":" + reader.getAttributeLocalName(i);
            String attributeNamespace = reader.getAttributeNamespace(i);
            element.setAttributeNS(
                    attributeNamespace == null || attributeNamespace.isEmpty()
                            ? null
                            : attributeNamespace,
                    name,
                    reader.getAttributeValue(i));
        }
        return element;
    }

    /**
     * 入力データを読み込む。
     */
    private Document readFeatureDocument(XMLStreamReader reader)
            throws Exception {
        Document document = documentBuilder.newDocument();
        Element root = createElement(reader, document);
        document.appendChild(root);
        Deque<Element> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty() && reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                Element child = createElement(reader, document);
                stack.peek().appendChild(child);
                stack.push(child);
            } else if (event == XMLStreamConstants.CHARACTERS
                    || event == XMLStreamConstants.CDATA) {
                stack.peek().appendChild(
                        document.createTextNode(reader.getText()));
            } else if (event == XMLStreamConstants.END_ELEMENT) {
                stack.pop();
            }
        }
        if (!stack.isEmpty()) {
            throw new IOException(
                    "Unexpected end of AdministrativeBoundary element.");
        }
        return document;
    }

    /**
     * 指定処理を実行する。
     */
    private static String fragment(String href) throws IOException {
        if (href == null || href.length() < 2 || href.charAt(0) != '#') {
            throw new IOException("Expected local GML reference, got: " + href);
        }
        return href.substring(1);
    }

    /**
     * 指定処理を実行する。
     */
    private <T> T resolve(Map<String, T> values, String id, String kind)
            throws IOException {
        T value = values.get(id);
        if (value != null) {
            return value;
        }
        String alternate = id.startsWith("_")
                ? id.substring(1)
                : "_" + id;
        value = values.get(alternate);
        if (value == null) {
            throw new IOException(
                    "Unresolved GML " + kind + " reference: #" + id);
        }
        aliasReferences++;
        return value;
    }

    /**
     * 指定処理を実行する。
     */
    private static boolean samePoint(
            double[] first, int firstOffset, double[] second, int secondOffset) {
        return Math.abs(first[firstOffset] - second[secondOffset]) <= 1e-10
                && Math.abs(first[firstOffset + 1]
                        - second[secondOffset + 1]) <= 1e-10;
    }

    /**
     * 出力データを書き込む。
     */
    private static void writeIntLittleEndian(
            ByteArrayOutputStream output, int value) {
        output.write(value & 0xff);
        output.write((value >>> 8) & 0xff);
        output.write((value >>> 16) & 0xff);
        output.write((value >>> 24) & 0xff);
    }

    /**
     * 出力データを書き込む。
     */
    private static void writeDoubleLittleEndian(
            ByteArrayOutputStream output, double value) {
        long bits = Double.doubleToLongBits(value);
        for (int i = 0; i < 8; i++) {
            output.write((int) ((bits >>> (8 * i)) & 0xff));
        }
    }

    /**
     * 指定処理を実行する。
     */
    private Curve resolveCurve(String href) throws IOException {
        /**
         * 指定処理を実行する。
         */
        return resolve(curves, fragment(href), "curve");
    }

    /**
     * 出力データを書き込む。
     */
    private byte[] writeRing(RingRef ring) throws IOException {
        List<double[]> segments = new ArrayList<>();
        int pointCount = 0;
        for (String href : ring.curveIds) {
            Curve curve = resolveCurve(href);
            for (double[] segment : curve.segments) {
                if (segment.length < 8 || segment.length % 2 != 0) {
                    throw new IOException("Invalid GML curve coordinate list.");
                }
                if (!segments.isEmpty()) {
                    double[] previous = segments.get(segments.size() - 1);
                    if (!samePoint(
                            previous, previous.length - 2, segment, 0)) {
                        throw new IOException(
                                "Adjacent GML curve segments do not connect.");
                    }
                    pointCount += segment.length / 2 - 1;
                } else {
                    pointCount += segment.length / 2;
                }
                segments.add(segment);
            }
        }
        if (pointCount < 4) {
            throw new IOException("A reconstructed GML ring is too short.");
        }
        double[] first = segments.get(0);
        double[] last = segments.get(segments.size() - 1);
        if (!samePoint(first, 0, last, last.length - 2)) {
            throw new IOException(
                    "A source GML ring is not closed; it was not repaired.");
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream(
                4 + pointCount * 16);
        /**
         * 出力データを書き込む。
         */
        writeIntLittleEndian(output, pointCount);
        for (int segmentIndex = 0; segmentIndex < segments.size(); segmentIndex++) {
            double[] segment = segments.get(segmentIndex);
            int start = segmentIndex == 0 ? 0 : 2;
            for (int i = start; i < segment.length; i += 2) {
                double latitude = segment[i];
                double longitude = segment[i + 1];
                /**
                 * 出力データを書き込む。
                 */
                writeDoubleLittleEndian(output, longitude);
                /**
                 * 出力データを書き込む。
                 */
                writeDoubleLittleEndian(output, latitude);
            }
        }
        return output.toByteArray();
    }

    /**
     * 出力データを書き込む。
     */
    private byte[] writeMultiPolygon(List<String> bounds) throws IOException {
        List<Surface> featureSurfaces = new ArrayList<>();
        for (String href : bounds) {
            featureSurfaces.add(
                    /**
                     * 指定処理を実行する。
                     */
                    resolve(surfaces, fragment(href), "surface"));
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(1);
        /**
         * 出力データを書き込む。
         */
        writeIntLittleEndian(output, 6);
        int polygonCount = 0;
        for (Surface surface : featureSurfaces) {
            polygonCount += surface.polygons.size();
        }
        /**
         * 出力データを書き込む。
         */
        writeIntLittleEndian(output, polygonCount);

        for (Surface surface : featureSurfaces) {
            for (PolygonRef polygon : surface.polygons) {
                output.write(1);
                /**
                 * 出力データを書き込む。
                 */
                writeIntLittleEndian(output, 3);
                /**
                 * 出力データを書き込む。
                 */
                writeIntLittleEndian(output, polygon.rings.size());
                for (RingRef ring : polygon.rings) {
                    byte[] ringBytes = writeRing(ring);
                    output.write(ringBytes, 0, ringBytes.length);
                }
            }
        }
        return output.toByteArray();
    }

    /**
     * 入力データを読み込む。
     */
    private List<String> readAttributes(Document document) throws Exception {
        List<String> values = new ArrayList<>(fieldExpressions.size());
        for (XPathExpression expression : fieldExpressions) {
            String value = (String) expression.evaluate(
                    document, XPathConstants.STRING);
            values.add(value == null ? "" : value.strip());
        }

        NodeList nodes = (NodeList) boundsExpression.evaluate(
                document, XPathConstants.NODESET);
        List<String> bounds = new ArrayList<>(nodes.getLength());
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Attr) {
                String href = node.getNodeValue();
                if (href != null && !href.isEmpty()) {
                    bounds.add(href);
                }
            }
        }
        if (bounds.isEmpty()) {
            throw new IOException(
                    "AdministrativeBoundary has no bounds reference.");
        }
        values.addAll(bounds);
        return values;
    }

    /**
     * 指定処理を実行する。
     */
    private static String escapeTsv(String value) {
        return value.replace("\\", "\\\\")
                .replace("\t", "\\t")
                .replace("\r", "\\r")
                .replace("\n", "\\n");
    }

    /**
     * 対象データを出力する。
     */
    private long export(Path input, Path output, long maxRows)
            throws Exception {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true);
        factory.setProperty(XMLInputFactory.IS_COALESCING, true);
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(
                XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);

        long rows = 0;
        /**
         * リソースを確保し、処理後に解放する。
         */
        try (InputStream stream = Files.newInputStream(input);
                BufferedWriter writer = Files.newBufferedWriter(
                        output, StandardCharsets.UTF_8)) {
            XMLStreamReader reader = factory.createXMLStreamReader(
                    stream, StandardCharsets.UTF_8.name());
            try {
                while (reader.hasNext() && rows < maxRows) {
                    int event = reader.next();
                    if (event != XMLStreamConstants.START_ELEMENT) {
                        continue;
                    }
                    String namespace = reader.getNamespaceURI();
                    String localName = reader.getLocalName();
                    if (GML_NS.equals(namespace) && "Curve".equals(localName)) {
                        /**
                         * 入力データを読み込む。
                         */
                        readCurve(reader);
                    } else if (GML_NS.equals(namespace)
                            && "Surface".equals(localName)) {
                        /**
                         * 入力データを読み込む。
                         */
                        readSurface(reader);
                    } else if ("AdministrativeBoundary".equals(localName)) {
                        Document feature = readFeatureDocument(reader);
                        List<String> values = readAttributes(feature);
                        List<String> attributes = new ArrayList<>(values.subList(0, 6));
                        List<String> bounds = values.subList(6, values.size());
                        byte[] wkb = writeMultiPolygon(bounds);
                        for (String value : attributes) {
                            writer.write(escapeTsv(value));
                            writer.write('\t');
                        }
                        writer.write(Base64.getEncoder().encodeToString(wkb));
                        writer.write('\n');
                        rows++;
                    }
                }
            } finally {
                reader.close();
            }
        }
        if (rows == 0) {
            throw new IOException("No AdministrativeBoundary rows were exported.");
        }
        return rows;
    }

    /**
     * Exports GML features to a UTF-8 TSV file whose geometry column is
     * Base64-encoded WKB.
     *
     * @param args command-line options: {@code --input}, {@code --output},
     *             and optionally {@code --max-rows}
     */
    public static void main(String[] args) {
        try {
            Options options = parseArguments(args);
            if (!Files.isRegularFile(options.input)) {
                throw new IOException("Input GML file not found: " + options.input);
            }
            Path parent = options.output.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            N03GmlExporter exporter = new N03GmlExporter();
            long rows = exporter.export(
                    options.input, options.output, options.maxRows);
            System.err.println(
                    "GML curves=" + exporter.curves.size()
                            + ", surfaces=" + exporter.surfaces.size()
                            + ", resolved identifier aliases="
                            + exporter.aliasReferences);
            System.out.println("ROWS=" + rows);
        } catch (Exception exception) {
            System.err.println("N03 GML export failed: " + exception.getMessage());
            exception.printStackTrace(System.err);
            System.exit(1);
        }
    }
}
