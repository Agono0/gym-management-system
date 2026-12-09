package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Every page root is a {@code StackPane} that stacks extra layers over its content: responsive
 * variant containers the controller re-parents when the window class changes, snackbars, sheets
 * and the overlay layer. A layer still sitting in the root is stretched to the whole page by the
 * StackPane, and a plain {@code Region} picks its whole bounds by default, so an empty variant
 * container silently swallowed every click on the page underneath it - the dashboard, schedule,
 * plan, equipment and finance pages all shipped that way.
 *
 * <p>This test reads every page FXML and asserts the property that keeps it from coming back: any
 * layer in the page root other than the content host, a known overlay control, or a layer that
 * declares itself invisible must declare {@code pickOnBounds="false"}, so clicks fall through it
 * to the page. It is a static check on the markup, which is where the defect lived, so it needs no
 * toolkit and covers all pages at once.
 */
class PageRootLayersTest {

    /** Pages that are not a routed page root (the sign-in overlay and the tab shell). */
    private static final Set<String> NOT_PAGE_ROOTS = Set.of("launch-gate", "main");

    /** Controls that are overlay layers by design: they take clicks only where they draw. */
    private static final Set<String> OVERLAY_LAYERS = Set.of(
            "M3Overlay", "M3SideSheet", "M3BottomSheet", "M3CommandPalette",
            "M3ParticleCanvas", "M3GlassPane");

    private static final List<String> PAGES = List.of(
            "app-shell", "attendance", "availability", "customer-list", "customer-profile",
            "dashboard", "equipment", "gym-floor-map", "login", "medical-profile", "membership",
            "payment", "progress", "schedule", "settings", "staff", "trainer-list",
            "trainer-profile", "workout");

    @Test
    void noLayerAboveAPageTakesItsClicks() throws Exception {
        List<String> offenders = new ArrayList<>();
        for (String page : PAGES) {
            if (NOT_PAGE_ROOTS.contains(page)) {
                continue;
            }
            Element root = root(page);
            if (root == null || !"StackPane".equals(localName(root))) {
                continue; // a root that is not a StackPane stacks nothing over its content
            }
            Element children = firstChildElement(root, "children");
            if (children == null) {
                continue;
            }
            List<Element> layers = elementChildren(children);
            for (int i = 0; i < layers.size(); i++) {
                Element layer = layers.get(i);
                if (i == 0) {
                    continue; // the content host itself
                }
                if (OVERLAY_LAYERS.contains(localName(layer))) {
                    continue;
                }
                if ("false".equals(layer.getAttribute("visible"))) {
                    continue; // an invisible layer is never picked
                }
                if (!"false".equals(layer.getAttribute("pickOnBounds"))) {
                    offenders.add(page + ".fxml: <" + localName(layer) + " fx:id=\""
                            + layer.getAttribute("fx:id") + "\"> covers the page and takes its clicks");
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "Page layers that can swallow clicks must declare pickOnBounds=\"false\": " + offenders);
    }

    private static Element root(String page) throws Exception {
        try (InputStream in = PageRootLayersTest.class.getResourceAsStream("/fxml/" + page + ".fxml")) {
            assertNotNull(in, "/fxml/" + page + ".fxml is missing");
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document document = factory.newDocumentBuilder().parse(in);
            return document.getDocumentElement();
        }
    }

    private static Element firstChildElement(Element parent, String name) {
        for (Element child : elementChildren(parent)) {
            if (name.equals(localName(child))) {
                return child;
            }
        }
        return null;
    }

    private static List<Element> elementChildren(Element parent) {
        List<Element> elements = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                elements.add((Element) node);
            }
        }
        return elements;
    }

    private static String localName(Element element) {
        String name = element.getLocalName();
        return name == null ? element.getNodeName() : name;
    }
}
