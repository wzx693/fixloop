package io.fixloop.feedback;

import io.fixloop.model.Failure;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 解析 surefire JUnit XML 报告为 {@link ParsedReport}。
 *
 * <p>使用 JDK 内置 DOM 解析（无额外依赖）。对缺字段降级处理，不抛异常。
 */
public class FailureParser {

    private final DocumentBuilder documentBuilder;

    public FailureParser() {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            this.documentBuilder = factory.newDocumentBuilder();
        } catch (Exception e) {
            throw new IllegalStateException("cannot init XML parser", e);
        }
    }

    public ParsedReport parse(String xml) {
        if (xml == null || xml.isBlank()) {
            return new ParsedReport(0, 0, List.of());
        }
        try {
            Document doc = documentBuilder.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            Element suite = firstDescendant(doc, "testsuite");
            if (suite == null) {
                return new ParsedReport(0, 0, List.of());
            }
            int runCount = intAttr(suite, "tests", 0);
            int failureCount = intAttr(suite, "failures", 0) + intAttr(suite, "errors", 0);
            List<Failure> failures = new ArrayList<>();
            NodeList testcases = doc.getElementsByTagName("testcase");
            for (int i = 0; i < testcases.getLength(); i++) {
                Element tc = (Element) testcases.item(i);
                Element failureEl = firstChild(tc, "failure");
                if (failureEl == null) {
                    failureEl = firstChild(tc, "error");
                }
                if (failureEl != null) {
                    failures.add(toFailure(tc, failureEl));
                }
            }
            return new ParsedReport(runCount, failureCount, failures);
        } catch (Exception e) {
            return new ParsedReport(0, 0, List.of());
        }
    }

    private Failure toFailure(Element testcase, Element failureEl) {
        String testName = attr(testcase, "name", "");
        String className = attr(testcase, "classname", "");
        String message = attr(failureEl, "message", "");
        String stackTrace = failureEl.getTextContent() == null ? "" : failureEl.getTextContent().trim();
        if (message.isEmpty() && !stackTrace.isEmpty()) {
            int nl = stackTrace.indexOf('\n');
            message = nl > 0 ? stackTrace.substring(0, nl).trim() : stackTrace;
        }
        return new Failure(testName, className, message, stackTrace);
    }

    private static Element firstChild(Element parent, String tag) {
        NodeList nl = parent.getElementsByTagName(tag);
        return nl.getLength() > 0 ? (Element) nl.item(0) : null;
    }

    private static Element firstDescendant(Document doc, String tag) {
        NodeList nl = doc.getElementsByTagName(tag);
        return nl.getLength() > 0 ? (Element) nl.item(0) : null;
    }

    private static String attr(Element e, String name, String def) {
        String v = e.getAttribute(name);
        return v == null || v.isEmpty() ? def : v;
    }

    private static int intAttr(Element e, String name, int def) {
        String v = e.getAttribute(name);
        if (v == null || v.isEmpty()) {
            return def;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException ex) {
            return def;
        }
    }
}
