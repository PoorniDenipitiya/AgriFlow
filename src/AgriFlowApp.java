import org.apache.jena.ontology.OntModel;
import org.apache.jena.ontology.OntModelSpec;
import org.apache.jena.query.*;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.util.FileManager;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.InputStream;

public class AgriFlowApp {

    private static void handleDistrictSelection(OntModel model, JTextArea resultArea) {
        String getDistrictsQuery = PREFIX +
                "SELECT DISTINCT ?district WHERE { " +
                "{ ?district rdf:type af:District . } UNION " +
                "{ ?district rdf:type af_hash:District . } }";

        Query query = QueryFactory.create(getDistrictsQuery);
        java.util.List<String> districtNames = new java.util.ArrayList<>();

        try (QueryExecution qexec = QueryExecutionFactory.create(query, model)) {
            ResultSet results = qexec.execSelect();
            while (results.hasNext()) {
                QuerySolution sol = results.nextSolution();
                districtNames.add(sol.getResource("district").getLocalName());
            }
        } catch (Exception ex) {
            resultArea.setText("Error loading districts: " + ex.getMessage());
            return;
        }

        if (districtNames.isEmpty()) {
            resultArea.setText("No districts found in the ontology.");
            return;
        }

        String selectedDistrict = (String) JOptionPane.showInputDialog(
                null,
                "Select a District to view Farmers and their Products:",
                "District Filter",
                JOptionPane.QUESTION_MESSAGE,
                null,
                districtNames.toArray(),
                districtNames.get(0)
        );

        if (selectedDistrict == null) {
            resultArea.setText("Operation cancelled.");
            return;
        }

        resultArea.setText("");
        resultArea.setForeground(new Color(100, 0, 150));
        resultArea.append("=== Farmers in " + selectedDistrict + " ===\n\n");

        String farmerQueryStr = PREFIX +
                "SELECT ?farmer ?product WHERE { " +
                "?farmer af_hash:residesIn ?district . " +
                "FILTER(STRAFTER(STR(?district), \"#\") = \"" + selectedDistrict + "\" || " +
                "STRAFTER(STR(?district), \"/\") = \"" + selectedDistrict + "\") " +
                "OPTIONAL { ?farmer af_hash:growsProduct ?product . } " +
                "}";

        Query fQuery = QueryFactory.create(farmerQueryStr);
        try (QueryExecution qexec = QueryExecutionFactory.create(fQuery, model)) {
            ResultSet results = qexec.execSelect();

            if (!results.hasNext()) {
                resultArea.append("No farmers found residing in this district.\n");
                return;
            }

            while (results.hasNext()) {
                QuerySolution sol = results.nextSolution();
                String farmerName = sol.getResource("farmer").getLocalName();
                String productName = sol.contains("product") ?
                        sol.getResource("product").getLocalName() : "No products recorded";

                resultArea.append("FARMER: " + farmerName + "\n");
                resultArea.append(" GROWS: " + productName + "\n");
                resultArea.append("--------------------------------------\n");
            }
        } catch (Exception ex) {
            resultArea.append("Error executing query: " + ex.getMessage());
        }
    }

    private static final String ONTOLOGY_FILE = "agriflow_inferred.owl";
    private static final String PREFIX =
            "PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> " +
                    "PREFIX af: <http://www.agriflow.com/ontology/agriflow.owl/> " +
                    "PREFIX af_hash: <http://www.agriflow.com/ontology/agriflow.owl#> ";

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            e.printStackTrace();
        }

        // ===== FRAME SETUP =====
        JFrame frame = new JFrame("AgriFlow – Smart Semantic Supply Chain Dashboard");
        frame.setSize(1100, 700);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLayout(new BorderLayout(15, 15)); // Added gaps between panels
        frame.getContentPane().setBackground(new Color(241, 245, 249)); // Modern light slate background

        // ===== HEADER =====
        JLabel header = new JLabel(" AgriFlow Semantic Intelligence Dashboard", SwingConstants.CENTER);
        header.setFont(new Font("Segoe UI", Font.BOLD, 28));
        header.setBorder(new EmptyBorder(25, 10, 25, 10));
        header.setOpaque(true);
        header.setBackground(new Color(15, 23, 42)); // Deep Slate 900
        header.setForeground(Color.WHITE);
        frame.add(header, BorderLayout.NORTH);

        // ===== LEFT PANEL (Navigation) =====
        JPanel leftPanel = new JPanel();
        leftPanel.setLayout(new GridLayout(9, 1, 0, 12)); // 9 buttons, 12px vertical gap
        leftPanel.setBorder(new EmptyBorder(20, 20, 20, 20));
        leftPanel.setBackground(new Color(30, 41, 59)); // Slate 800
        leftPanel.setPreferredSize(new Dimension(300, 0)); // Fixed width for sidebar

        String[] options = {
                "1. High-Risk Shipments",
                "2. Damaged Shipments",
                "3. Export Quality Products",
                "4. Spoilage Alerts (<24h)",
                "5. Capacity Violations",
                "6. Export District Intelligence",
                "7. Farmers by District",
                "8. Climate Violations",
                "9. Safe Shipments"
        };

        JButton[] buttons = new JButton[options.length];
        for (int i = 0; i < options.length; i++) {
            buttons[i] = createStyledButton(options[i]);
            leftPanel.add(buttons[i]);
        }

        frame.add(leftPanel, BorderLayout.WEST);

        // ===== CENTER RESULT PANEL =====
        JPanel centerPanel = new JPanel(new BorderLayout());
        centerPanel.setBackground(new Color(241, 245, 249));
        centerPanel.setBorder(new EmptyBorder(10, 0, 20, 20));

        JTextArea resultArea = new JTextArea();
        resultArea.setFont(new Font("Consolas", Font.PLAIN, 15)); // Slightly larger font
        resultArea.setEditable(false);
        resultArea.setMargin(new Insets(15, 15, 15, 15)); // Internal padding
        resultArea.setBackground(Color.WHITE);

        JScrollPane scrollPane = new JScrollPane(resultArea);
        scrollPane.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(203, 213, 225), 1),
                " Query Results Log ",
                TitledBorder.LEFT,
                TitledBorder.TOP,
                new Font("Segoe UI", Font.BOLD, 14),
                new Color(71, 85, 105)
        ));

        centerPanel.add(scrollPane, BorderLayout.CENTER);
        frame.add(centerPanel, BorderLayout.CENTER);

        // ===== LOAD ONTOLOGY =====
        OntModel model = ModelFactory.createOntologyModel(OntModelSpec.OWL_MEM_RULE_INF);
        InputStream in = FileManager.get().open(ONTOLOGY_FILE);
        if(in == null){
            resultArea.setText("ERROR: Cannot find agriflow_inferred.owl");
            frame.setVisible(true);
            return;
        }
        model.read(in, null);
        resultArea.setText("System Initialized.\nOntology loaded successfully.\n\nSelect a query from the sidebar to begin.");
        resultArea.setForeground(new Color(71, 85, 105)); // Default gray

        // ===== BUTTON ACTIONS =====
        for(int i = 0; i < buttons.length; i++){
            int index = i;
            buttons[i].addActionListener(e -> executeQuery(index, model, resultArea));
        }

        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    // Helper method to create hover-enabled buttons
    private static JButton createStyledButton(String text) {
        JButton button = new JButton(text);
        button.setFocusPainted(false);
        button.setFont(new Font("Segoe UI", Font.BOLD, 14));

        button.setForeground(new Color(15, 23, 42)); // Deep Slate/Navy text for high contrast
        button.setBackground(new Color(248, 250, 252)); // Clean, light background

        button.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));

        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                button.setBackground(new Color(226, 232, 240)); // Slightly darker grey/blue on hover
            }
            @Override
            public void mouseExited(MouseEvent e) {
                button.setBackground(new Color(248, 250, 252)); // Back to normal light color
            }
        });
        return button;
    }

    private static void executeQuery(int index, OntModel model, JTextArea resultArea){
        resultArea.setText("");
        String queryString = "";

        switch(index){
            case 0: // High Risk
                resultArea.setForeground(new Color(220, 38, 38));
                queryString = PREFIX +
                        "SELECT ?shipment ?product ?lorry WHERE { " +
                        "?shipment rdf:type af:HighRiskShipment . " +
                        "?shipment af:containsProduct ?product . " +
                        "?shipment af:transportedBy ?lorry . }";
                break;

            case 1: // Damaged
                resultArea.setForeground(new Color(147, 51, 234));
                queryString = PREFIX +
                        "SELECT ?shipment ?product ?packaging WHERE { " +
                        "?shipment rdf:type af:DamagedShipment . " +
                        "?shipment af:containsProduct ?product . " +
                        "?shipment af:packedIn ?packaging . }";
                break;

            case 2: // Export Quality
                resultArea.setForeground(new Color(22, 163, 74));
                queryString = PREFIX +
                        "SELECT ?product ?price WHERE { " +
                        "?product rdf:type af:ExportQuality . " +
                        "OPTIONAL { ?product af:marketPriceLKR ?price . }}";
                break;

            case 3: // Spoilage
                resultArea.setForeground(new Color(234, 88, 12));
                queryString = PREFIX +
                        "SELECT ?shipment ?product ?shelfLife WHERE { " +
                        "?shipment af:containsProduct ?product . " +
                        "?product af:shelfLifeHours ?shelfLife . " +
                        "FILTER (?shelfLife < 24) } ORDER BY ASC(?shelfLife)";
                break;

            case 4: // Capacity Violations
                resultArea.setForeground(new Color(220, 38, 38));
                queryString = PREFIX +
                        "SELECT ?shipment ?weight ?vehicle ?capacity WHERE { " +
                        "?shipment af:shipmentWeightKg ?weight . " +
                        "?shipment af:transportedBy ?vehicle . " +
                        "?vehicle af:vehicleCapacityKg ?capacity . " +
                        "FILTER (?weight > ?capacity) }";
                break;

            case 5: // Export District Intelligence
                resultArea.setForeground(new Color(37, 99, 235));
                queryString = PREFIX +
                        "SELECT DISTINCT ?district ?product WHERE { " +
                        "?product rdf:type af:ExportQuality . " +
                        "?product af:grownIn ?district . }";
                break;

            case 6: // Farmers by District
                handleDistrictSelection(model, resultArea);
                return;

            case 7: // Climate Violations
                resultArea.setForeground(new Color(220, 38, 38));
                queryString = PREFIX +
                        "SELECT ?product ?district ?zone WHERE { " +
                        "?product af:grownIn ?district . " +
                        "?district af:hasClimateZone ?zone . " +
                        "FILTER NOT EXISTS { ?product af:compatibleWith ?zone . } }";
                break;

            case 8: // Safe Shipments
                resultArea.setForeground(new Color(22, 163, 74));
                queryString = PREFIX +
                        "SELECT ?shipment ?product ?vehicle WHERE { " +
                        "?shipment rdf:type af:SafeShipment . " +
                        "?shipment af:containsProduct ?product . " +
                        "?shipment af:transportedBy ?vehicle . }";
                break;
        }

        Query query = QueryFactory.create(queryString);

        try(QueryExecution qexec = QueryExecutionFactory.create(query, model)){
            ResultSet results = qexec.execSelect();

            if(!results.hasNext()){
                resultArea.append("No results found for this query.\n");
                return;
            }

            while(results.hasNext()){
                QuerySolution sol = results.nextSolution();
                resultArea.append(formatResult(index, sol));
            }

        } catch(Exception ex){
            resultArea.append("Error: " + ex.getMessage());
        }
    }

    private static String formatResult(int index, QuerySolution sol){
        switch(index){
            case 0:
                return "[HIGH RISK] " +
                        sol.getResource("shipment").getLocalName() +
                        " | Product: " +
                        sol.getResource("product").getLocalName() +
                        " | Vehicle: " +
                        sol.getResource("lorry").getLocalName() + "\n";

            case 1:
                return "[DAMAGED] " +
                        sol.getResource("shipment").getLocalName() +
                        " | Product: " +
                        sol.getResource("product").getLocalName() +
                        " | Packaging: " +
                        sol.getResource("packaging").getLocalName() + "\n";

            case 2:
                String price = sol.contains("price") ?
                        sol.getLiteral("price").getString() : "No Price";
                return "[EXPORT QUALITY] " +
                        sol.getResource("product").getLocalName() +
                        " | LKR: " + price + "\n";

            case 3:
                return "[SPOILAGE ALERT] " +
                        sol.getResource("shipment").getLocalName() +
                        " contains " +
                        sol.getResource("product").getLocalName() +
                        " | Shelf Life: " +
                        sol.getLiteral("shelfLife").getInt() + "h\n";

            case 4:
                return "[CAPACITY VIOLATION] " +
                        sol.getResource("shipment").getLocalName() +
                        " | Weight: " +
                        sol.getLiteral("weight").getInt() +
                        "kg | Capacity: " +
                        sol.getLiteral("capacity").getInt() + "kg\n";

            case 5:
                return "[EXPORT DISTRICT] " +
                        sol.getResource("district").getLocalName() +
                        " | Product: " +
                        sol.getResource("product").getLocalName() + "\n";

            case 6:
                return "[FARMER @ DAMBULLA] " +
                        sol.getResource("farmer").getLocalName() + "\n";

            case 7:
                return "[CLIMATE VIOLATION] " +
                        sol.getResource("product").getLocalName() +
                        " grown in " +
                        sol.getResource("district").getLocalName() + "\n";

            case 8:
                return "[SAFE SHIPMENT] " +
                        sol.getResource("shipment").getLocalName() +
                        " | Product: " +
                        sol.getResource("product").getLocalName() +
                        " | Vehicle: " +
                        sol.getResource("vehicle").getLocalName() + "\n";
        }
        return "";
    }
}