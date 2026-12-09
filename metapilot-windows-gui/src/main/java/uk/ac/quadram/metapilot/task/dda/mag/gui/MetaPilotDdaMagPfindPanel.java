package uk.ac.quadram.metapilot.task.dda.mag.gui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.control.Alert.AlertType;
import java.util.Optional;
import uk.ac.quadram.metapilot.task.common.gui.MetaPilotIOPanelFX;
import uk.ac.quadram.metapilot.task.common.gui.ConsolePanel;
import uk.ac.quadram.metapilot.task.common.gui.MetadataConfigurationPanel;
import uk.ac.quadram.metapilot.task.common.gui.IsobaricLabelingPanel;
import uk.ac.quadram.metapilot.task.common.gui.MagDatabaseSettingsPanel;
import uk.ac.quadram.metapilot.task.common.gui.PFindModificationPanel;
import uk.ac.quadram.metapilot.task.common.gui.ParameterSection;
import uk.ac.quadram.metapilot.core.mag.Marker4ResourcePreparer;
import uk.ac.quadram.metapilot.core.MGYG.HapExtractor;
import uk.ac.quadram.metapilot.dbSearch.pfind.PFindEnzymes;
import uk.ac.quadram.metapilot.task.mag.MagDbItem;
import uk.ac.quadram.metapilot.task.dda.igc.gui.MetaPilotDdaIgcMaxQuantPanel;
import uk.ac.quadram.metapilot.task.par.MetaData;
import uk.ac.quadram.metapilot.resources.MetaResourceParameters;
import uk.ac.quadram.metapilot.resources.MetaResourceParameters.ToolType;
import uk.ac.quadram.metapilot.resources.MetaResourceIO;
import uk.ac.quadram.metapilot.task.mag.GenomeSelectionCut;
import uk.ac.quadram.metapilot.task.mag.MarkerGenomeSelector;
import uk.ac.quadram.metapilot.task.common.gui.MetaPilotIOPanelFX.ExperimentRow;
import javafx.application.Platform;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import uk.ac.quadram.metapilot.task.dda.mag.par.DDAMagPfindParameters;
import uk.ac.quadram.metapilot.task.dda.mag.task.DDAMagPfindTask;
import uk.ac.quadram.metapilot.task.dda.mag.par.DDAMagPfindParameterIO;
import uk.ac.quadram.metapilot.task.mag.MagDbItem.MagVersion;
import uk.ac.quadram.metapilot.task.common.gui.AbstractWorkflowPanel;

public class MetaPilotDdaMagPfindPanel extends AbstractWorkflowPanel<DDAMagPfindParameters> {
    // UI Components - Database specific
    private MetaPilotIOPanelFX ioPanel;
    private MagDatabaseSettingsPanel magDatabasePanel;
    private ToggleGroup quantModeGroup;

    // Reusable UI Components
    private MetadataConfigurationPanel metadataPanel;
    private IsobaricLabelingPanel isobaricPanel;
    // pFind uses a different modification system - no modifications panel needed

    // Parameter Panel Components
    private ComboBox<String> enzymeComboBox;
    private Spinner<Integer> missedCleavagesSpinner;
    private ComboBox<String> digestionModeComboBox;

    // Additional parameters
    private ComboBox<Integer> threadsComboBox;
    private ComboBox<String> ms2ScanModeComboBox;
    private ComboBox<String> searchModeComboBox;
    private ComboBox<String> genomeSelectorComboBox;
    private GenomeStopControls genomeStopControls;
    private ProgressBar genomeSelectorProgressBar;
    private Label genomeSelectorStatusLabel;
    /** Flag to suppress Marker4 popup when programmatically loading parameters (setOnAction fires on setValue) */
    private boolean suppressMarker4CheckOnLoad = false;
    private CheckBox generateSampleSpecificDBCheckBox;
    private CheckBox spectraClusteringCheckBox;
    private CheckBox intensityNormalizationCheckBox;
    private CheckBox matchBetweenRunsCheckBox;

    // Reusable pFind modifications panel
    private PFindModificationPanel pfindModificationsPanel;

    // Data
    private ObservableList<String> enzymes = FXCollections.observableArrayList();
    
    private MetaResourceParameters resourceParams;

    // Pangenome variant check settings have no controls; kept from the loaded
    // parameter file so saving from the UI does not reset hand-edited values.
    private final uk.ac.quadram.metapilot.core.variant.PangenomeVariantSettings pangenomeVariantSettings =
            new uk.ac.quadram.metapilot.core.variant.PangenomeVariantSettings();
    private double undecidableToleranceDa = DDAMagPfindParameters.DEFAULT_UNDECIDABLE_TOLERANCE_DA;
    
    public MetaPilotDdaMagPfindPanel(MagDbItem[] magDbItems, MetaResourceParameters resourceParams) {
        // Call parent constructor first
        super();
        
        // Initialize parameter IO instance
		parameterIO = new DDAMagPfindParameterIO();
		this.resourceParams = resourceParams;
		
        System.out.println("DEBUG: MetaPilotDdaMagPfindPanel() constructor started");
        try {
            loadEnzymes();
            // Initialize MAG databases from parameter
            System.out.println("DEBUG: Loading MAG databases...");
            System.out.println("DEBUG: Found " + (magDbItems != null ? magDbItems.length : 0) + " MAG database items");
            initializeSpecificUI();
            // Now set MAG databases after UI is initialized
            setAvailableMagDatabases(magDbItems);
            System.out.println("DEBUG: MetaPilotDdaMagPfindPanel(MetaParameterMag) constructor completed successfully");
        } catch (Exception e) {
            System.err.println("ERROR: Exception in MetaPilotDdaMagPfindPanel constructor: " + e.getMessage());
            e.printStackTrace();
            throw e;
        }
    }

    private void initializeSpecificUI() {
        System.out.println("DEBUG: initializeUI() started");
        try {
            System.out.println("DEBUG: Setting basic panel properties...");
            setSpacing(10);
            setPadding(new Insets(10));
            setMinWidth(1200);
            setMinHeight(800);
            setPrefWidth(1600);
            setPrefHeight(900);

            System.out.println("DEBUG: Creating reusable UI components...");
            // Initialize reusable components
            consolePanel = new ConsolePanel();
            metadataPanel = new MetadataConfigurationPanel(true);
            isobaricPanel = new IsobaricLabelingPanel();
            // pFind doesn't use the ModificationsPanel - it has its own modification system
            magDatabasePanel = new MagDatabaseSettingsPanel();
            
            // Set up callbacks for parameter updates
            metadataPanel.setParameterUpdateCallback(this::updateParameterView);
            isobaricPanel.setParameterUpdateCallback(() -> {
                updateParameterView();
                updateMetadataTable(); // Also update metadata when isobaric settings change
            });
            // pFind doesn't use modifications panel callback
            magDatabasePanel.setParameterUpdateCallback(this::updateParameterView);
            configureConsolePanel(consolePanel);

            System.out.println("DEBUG: Creating tab pane...");
            // Create tab pane with responsive sizing
            TabPane tabPane = new TabPane();
            tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
            tabPane.setMinWidth(980);
            tabPane.setMinHeight(780);
            VBox.setVgrow(tabPane, Priority.ALWAYS);

            System.out.println("DEBUG: Creating IO tab...");
            // Create tabs
            Tab ioTab = new Tab("Input/Output");
            ioTab.setContent(createIOTab());

            System.out.println("DEBUG: Creating Parameters tab...");
            Tab paramTab = new Tab("Parameters");
            paramTab.setContent(createParametersTab());

            System.out.println("DEBUG: Creating Console tab...");
            Tab consoleTab = new Tab("Console");
            consoleTab.setContent(consolePanel);

            System.out.println("DEBUG: Adding tabs to tab pane...");
            tabPane.getTabs().addAll(ioTab, paramTab, consoleTab);

            System.out.println("DEBUG: Adding tab change listener...");
            // Add tab change listener to update metadata when Parameters tab is selected
            // and save parameters when Console tab is selected
            tabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
                if (newTab == paramTab) {
                    updateMetadataTableFromIOPanel();
                } else if (newTab == consoleTab) {
                    // Save current parameters when Console tab is selected
                    try {
                        consolePanel.appendConsoleText("Auto-saving parameters when switching to Console tab...\n");
                        DDAMagPfindParameters currentParams = collectParametersFromUI();
                        if (currentParams != null) {
                            boolean saved = parameterIO.saveLastUsedParameters(currentParams);
                            if (saved) {
                                consolePanel.appendConsoleText("✓ Parameters auto-saved to config folder\n");
                                LOGGER.info("Successfully auto-saved parameters to config folder when Console tab was selected");
                            } else {
                                consolePanel.appendConsoleText("WARNING: Failed to auto-save parameters to config folder\n");
                                LOGGER.warn("Failed to auto-save parameters to config folder when Console tab was selected");
                            }
                            
                            // Also save preferences
                            boolean prefsSaved = parameterIO.savePreferences(currentParams);
                            if (prefsSaved) {
                                consolePanel.appendConsoleText("✓ Preferences auto-saved\n");
                            } else {
                                consolePanel.appendConsoleText("WARNING: Failed to auto-save preferences\n");
                            }
                        } else {
                            consolePanel.appendConsoleText("WARNING: No parameters to auto-save\n");
                            LOGGER.warn("No parameters to auto-save when Console tab was selected");
                        }
                    } catch (Exception e) {
                        String errorMsg = "ERROR: Failed to auto-save parameters: " + e.getMessage();
                        consolePanel.appendConsoleText(errorMsg + "\n");
                        LOGGER.warn("Failed to auto-save parameters when Console tab was selected: " + e.getMessage(), e);
                    }
                }
            });

            System.out.println("DEBUG: Adding tab pane to main panel...");
            // Add tab pane to main panel
            getChildren().add(tabPane);
            
            System.out.println("DEBUG: initializeUI() completed successfully");
            
            // Load parameters after UI is fully initialized
            Platform.runLater(() -> {
                loadLastUsedParameters();
                
                // Add window close event handler to save parameters
                setupWindowCloseHandler();
            });
        } catch (Exception e) {
            System.err.println("ERROR: Exception in initializeUI(): " + e.getMessage());
            e.printStackTrace();
            throw e;
        }
    }

    @Override
    protected String getWorkflowName() {
        return "DDA MAG pFind";
    }
    
    @Override
    public VBox createIOTab() {
        System.out.println("DEBUG: createIOTab() started");
        try {
            VBox tabContent = new VBox(10);
            tabContent.setPadding(new Insets(10));
            System.out.println("DEBUG: Creating MetaLabIOPanelFX...");
            ioPanel = new MetaPilotIOPanelFX();
            System.out.println("DEBUG: Adding components to IO tab...");
            tabContent.getChildren().addAll(
                createSectionTitle("Input/Output Settings"),
                ioPanel,
                createSectionTitle("Database Settings"),
                magDatabasePanel
            );
            System.out.println("DEBUG: createIOTab() completed successfully");
            return tabContent;
        } catch (Exception e) {
            System.err.println("ERROR: Exception in createIOTab(): " + e.getMessage());
            e.printStackTrace();
            throw e;
        }
    }


    // Load available MAG databases
    public void setAvailableMagDatabases(MagDbItem[] magDbItems) {
        System.out.println("DEBUG: setAvailableMagDatabases called with " + (magDbItems != null ? magDbItems.length : 0) + " items");
        if (magDatabasePanel != null) {
            magDatabasePanel.setAvailableMagDatabases(magDbItems);
            System.out.println("DEBUG: Set MAG databases in reusable panel");
        } else {
            System.out.println("DEBUG: magDatabasePanel is null - UI not initialized yet");
        }
    }
    

    @Override
    public VBox createParametersTab() {
        VBox tabContent = new VBox(10);
        tabContent.setPadding(new Insets(10));
        tabContent.setMinWidth(960);
        
        // Create main grid layout for parameters with 2-column responsive sizing
        GridPane mainGrid = new GridPane();
        mainGrid.setHgap(15);
        mainGrid.setVgap(15);
        mainGrid.setPadding(new Insets(10));
        mainGrid.setMinWidth(940);
        
        // Column constraints for 2-column layout (50% + 50%) with minimum widths
        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(50);
        col1.setMinWidth(450);
        col1.setHgrow(Priority.ALWAYS);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(50);
        col2.setMinWidth(450);
        col2.setHgrow(Priority.ALWAYS);
        mainGrid.getColumnConstraints().addAll(col1, col2);
        
        // Row constraints for proper height distribution
        RowConstraints row1 = new RowConstraints();
        row1.setVgrow(Priority.ALWAYS);
        mainGrid.getRowConstraints().add(row1);
        
        // Left column: Enzyme Settings, Additional Parameters, Modifications (stacked) - NO taxonomic analysis for MAG
        VBox leftColumn = new VBox(15);
        leftColumn.setMinWidth(430);
        TitledPane enzymeSection = createEnzymeSection();
        VBox additionalParamsSection = createAdditionalParametersSection();
        
        pfindModificationsPanel = new PFindModificationPanel(this::updateParameterView);
        leftColumn.getChildren().addAll(enzymeSection, additionalParamsSection, pfindModificationsPanel);
        GridPane.setVgrow(leftColumn, Priority.ALWAYS);
        
        // Right column: Quantitative Mode and Metadata Configuration (stacked)
        VBox rightColumn = new VBox(15);
        rightColumn.setMinWidth(430);
        TitledPane quantModeSection = createQuantitativeModeSection();
        
        rightColumn.getChildren().addAll(quantModeSection, metadataPanel);
        GridPane.setVgrow(rightColumn, Priority.ALWAYS);
        
        // Add columns to grid
        mainGrid.add(leftColumn, 0, 0);
        mainGrid.add(rightColumn, 1, 0);
        
        tabContent.getChildren().add(ParameterSection.createViewport(mainGrid));
        return tabContent;
    }
    
    private TitledPane createQuantitativeModeSection() {
        VBox section = new VBox(10);
        
        quantModeGroup = new ToggleGroup();
        
        // Radio buttons for quantitative modes
        RadioButton labelFreeRadio = new RadioButton("Label-free");
        labelFreeRadio.setToggleGroup(quantModeGroup);
        labelFreeRadio.setSelected(true);
        RadioButton isobaricRadio = new RadioButton("Isobaric");
        isobaricRadio.setToggleGroup(quantModeGroup);
        
        HBox radioBox = new HBox(15);
        radioBox.setAlignment(Pos.CENTER_LEFT);
        radioBox.getChildren().addAll(labelFreeRadio, isobaricRadio);

        intensityNormalizationCheckBox = new CheckBox("Intensity normalisation");
        intensityNormalizationCheckBox.setSelected(true);
        intensityNormalizationCheckBox.setTooltip(new Tooltip(
                "Equalises each file's total intensity in the label-free FlashLFQ step. Turn this off when that total is the measurement, such as biomass, total protein, or a growth design. The isobaric reference-channel median does not follow this switch."));
        intensityNormalizationCheckBox.setOnAction(e -> updateParameterView());
        matchBetweenRunsCheckBox = new CheckBox("Match between runs");
        matchBetweenRunsCheckBox.setSelected(true);
        matchBetweenRunsCheckBox.setTooltip(new Tooltip(
                "Fills a peptide intensity in a run where it was not identified, using the other runs. Off keeps only intensities detected in that run. Used by the label-free FlashLFQ step; the isobaric reference-channel median does not follow this switch."));
        matchBetweenRunsCheckBox.setOnAction(e -> updateParameterView());
        HBox quantOptions = new HBox(18, intensityNormalizationCheckBox, matchBetweenRunsCheckBox);
        quantOptions.setAlignment(Pos.CENTER_LEFT);
        
        // StackPane for overlapping panels
        StackPane labelingStackPane = new StackPane();
        labelingStackPane.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(labelingStackPane, Priority.ALWAYS);
        
        isobaricPanel.setMinHeight(200);
        isobaricPanel.setPrefHeight(220);
        isobaricPanel.setMaxHeight(Double.MAX_VALUE);
        isobaricPanel.setVisible(false);
        isobaricPanel.setManaged(false);
        labelingStackPane.getChildren().add(isobaricPanel);
        
        labelFreeRadio.setOnAction(e -> {
            isobaricPanel.setVisible(false);
            isobaricPanel.setManaged(false);
            setLabelFreeQuantOptionsEnabled(true);
            updateParameterView();
            updateMetadataTable();
        });
        
        isobaricRadio.setOnAction(e -> {
            isobaricPanel.setVisible(true);
            isobaricPanel.setManaged(true);
            setLabelFreeQuantOptionsEnabled(false);
            updateParameterView();
            updateMetadataTable();
        });
        
        section.getChildren().addAll(radioBox, quantOptions, labelingStackPane);
        return ParameterSection.create("Quantitative Mode", section);
    }
    
    private void setLabelFreeQuantOptionsEnabled(boolean enabled) {
        if (intensityNormalizationCheckBox != null) {
            intensityNormalizationCheckBox.setDisable(!enabled);
        }
        if (matchBetweenRunsCheckBox != null) {
            matchBetweenRunsCheckBox.setDisable(!enabled);
        }
    }

    private Label createSectionTitle(String title) {
        Label label = new Label(title);
        label.setFont(Font.font("System", FontWeight.BOLD, 14));
        label.setTextFill(Color.DARKBLUE);
        return label;
    }
    
    private TitledPane createEnzymeSection() {
        
        HBox enzymeParamsBox = new HBox(15);
        enzymeParamsBox.setAlignment(Pos.CENTER_LEFT);
        
        VBox enzymeBox = new VBox(5);
        enzymeBox.setMinWidth(140);
        HBox.setHgrow(enzymeBox, Priority.ALWAYS);
        Label enzymeLabel = new Label("Enzyme:");
        enzymeLabel.setStyle("-fx-font-weight: bold;");
        enzymeBox.getChildren().add(enzymeLabel);
        
        enzymeComboBox = new ComboBox<>(enzymes);
        enzymeComboBox.setMinWidth(140);
        enzymeComboBox.setPrefWidth(160);
        enzymeComboBox.setMaxWidth(Double.MAX_VALUE);
        enzymeComboBox.setTooltip(new Tooltip(PFindEnzymes.TOOLTIP));
        if (enzymes.size() > 0) {
            enzymeComboBox.setValue(enzymes.get(0));
        }
        enzymeComboBox.setOnAction(e -> updateParameterView());
        enzymeBox.getChildren().add(enzymeComboBox);
        
        VBox missedCleavagesBox = new VBox(5);
        missedCleavagesBox.setMinWidth(100);
        Label missedLabel = new Label("Missed Cleavages:");
        missedLabel.setStyle("-fx-font-weight: bold;");
        missedCleavagesSpinner = new Spinner<>(0, 5, 2);
        missedCleavagesSpinner.setMinWidth(100);
        missedCleavagesSpinner.setPrefWidth(100);
        missedCleavagesSpinner.setMaxWidth(Double.MAX_VALUE);
        missedCleavagesSpinner.valueProperty().addListener((obs, oldVal, newVal) -> updateParameterView());
        missedCleavagesBox.getChildren().add(missedLabel);
        missedCleavagesBox.getChildren().add(missedCleavagesSpinner);
        
        VBox digestionModeBox = new VBox(5);
        digestionModeBox.setMinWidth(140);
        HBox.setHgrow(digestionModeBox, Priority.ALWAYS);
        Label digestionLabel = new Label("Digestion Mode:");
        digestionLabel.setStyle("-fx-font-weight: bold;");
        digestionModeBox.getChildren().add(digestionLabel);
        
        // pFind has only 3 digest modes: 0=Non-Specific, 1=Semi-Specific, 3=Fully-Specific
        digestionModeComboBox = new ComboBox<>(FXCollections.observableArrayList(
            "Fully-Specific", "Semi-Specific", "Non-Specific"));
        digestionModeComboBox.setMinWidth(140);
        digestionModeComboBox.setPrefWidth(160);
        digestionModeComboBox.setMaxWidth(Double.MAX_VALUE);
        digestionModeComboBox.setValue("Fully-Specific");
        digestionModeComboBox.setOnAction(e -> updateParameterView());
        digestionModeBox.getChildren().add(digestionModeComboBox);
        
        enzymeParamsBox.getChildren().addAll(enzymeBox, missedCleavagesBox, digestionModeBox);
        
        return ParameterSection.create("Enzyme settings", enzymeParamsBox);
    }
    
	private VBox createAdditionalParametersSection() {
		GridPane paramGrid = new GridPane();
		paramGrid.setHgap(15);
		paramGrid.setVgap(8);

		ColumnConstraints col1 = new ColumnConstraints();
		col1.setPercentWidth(50);
		ColumnConstraints col2 = new ColumnConstraints();
		col2.setPercentWidth(50);
		paramGrid.getColumnConstraints().addAll(col1, col2);

		Label threadsLabel = new Label("Threads:");
		threadsLabel.setStyle("-fx-font-weight: bold;");
		threadsComboBox = new ComboBox<>();
		threadsComboBox.setMinWidth(100);
		threadsComboBox.setPrefWidth(100);
		threadsComboBox.setMaxWidth(Double.MAX_VALUE);

		// Populate with thread count options (1 to available processors)
		ObservableList<Integer> threadOptions = FXCollections.observableArrayList();
		for (int i = 1; i <= Runtime.getRuntime().availableProcessors(); i++) {
			threadOptions.add(i);
		}
		threadsComboBox.setItems(threadOptions);
		threadsComboBox.setValue(4); // Default value
		threadsComboBox.valueProperty().addListener((obs, oldVal, newVal) -> updateParameterView());

		VBox threadsBox = new VBox(5);
		threadsBox.getChildren().addAll(threadsLabel, threadsComboBox);

		Label ms2Label = new Label("MS2 Scan Mode:");
		ms2Label.setStyle("-fx-font-weight: bold;");
		ms2ScanModeComboBox = new ComboBox<>(
				FXCollections.observableArrayList("HCD-FTMS", "HCD-ITMS", "CID-FTMS", "CID-ITMS"));
		ms2ScanModeComboBox.setValue("HCD-FTMS");
		ms2ScanModeComboBox.setMinWidth(100);
		ms2ScanModeComboBox.setPrefWidth(120);
		ms2ScanModeComboBox.setMaxWidth(Double.MAX_VALUE);
		ms2ScanModeComboBox.setOnAction(e -> updateParameterView());

		VBox ms2Box = new VBox(5);
		ms2Box.getChildren().addAll(ms2Label, ms2ScanModeComboBox);

		Label searchModeLabel = new Label("Search mode:");
		searchModeLabel.setStyle("-fx-font-weight: bold;");
		searchModeComboBox = new ComboBox<>(FXCollections.observableArrayList("Closed search", "Open search"));
		searchModeComboBox.setMinWidth(140);
		searchModeComboBox.setPrefWidth(160);
		searchModeComboBox.setMaxWidth(Double.MAX_VALUE);
		searchModeComboBox.setValue("Closed search");
		searchModeComboBox.setOnAction(e -> updateParameterView());
		VBox searchModeBox = new VBox(5);
		searchModeBox.getChildren().addAll(searchModeLabel, searchModeComboBox);

		paramGrid.add(searchModeBox, 0, 0);
		paramGrid.add(ms2Box, 1, 0);
		paramGrid.add(threadsBox, 0, 1);
		GridPane.setValignment(threadsBox, javafx.geometry.VPos.TOP);

		Label genomeSelectorLabel = new Label("Marker set");
		genomeSelectorLabel.setStyle("-fx-font-weight: bold;");
		genomeSelectorLabel.setMinWidth(Region.USE_PREF_SIZE);
		genomeSelectorComboBox = new ComboBox<>(
				FXCollections.observableArrayList(MagDbItem.MARKER2, MagDbItem.MARKER4));
		genomeSelectorComboBox.setMinWidth(110);
		genomeSelectorComboBox.setPrefWidth(110);
		genomeSelectorComboBox.setMaxWidth(110);
		genomeSelectorComboBox.setValue(MagDbItem.MARKER2);
		genomeSelectorComboBox.setPromptText("Genome selection workflow");
		genomeSelectorComboBox.setOnAction(e -> {
			updateParameterView();
			if (!MagDbItem.MARKER4.equals(genomeSelectorComboBox.getValue())) {
				genomeSelectorProgressBar.setVisible(false);
				genomeSelectorProgressBar.setProgress(0);
				if (genomeSelectorStatusLabel != null)
					genomeSelectorStatusLabel.setText("");
				return;
			}
			// Quick check: do required files already exist?
			if (marker4RequiredFilesExist()) {
				if (genomeSelectorStatusLabel != null)
					genomeSelectorStatusLabel.setText("Available");
				genomeSelectorProgressBar.setVisible(false);
				genomeSelectorProgressBar.setProgress(0);
				return;
			}
			// When loading parameters programmatically, do not show popup - user hasn't switched to Parameters yet
			if (suppressMarker4CheckOnLoad) {
				if (genomeSelectorStatusLabel != null)
					genomeSelectorStatusLabel.setText("Not available");
				return;
			}
			// Files missing: show status and ask user if they want to generate now
			if (genomeSelectorStatusLabel != null)
				genomeSelectorStatusLabel.setText("Not available");
			Alert confirmAlert = new Alert(AlertType.CONFIRMATION);
			confirmAlert.setTitle("Marker4 files missing");
			confirmAlert.setHeaderText("Generate required files for 4-markers?");
			confirmAlert
					.setContentText("Marker4 requires Marker4.fasta and genomes-taxa.tsv. "
							+ "These files are missing for the selected MAG database.\n\n"
							+ "Generate them now? This may take some time.");
			confirmAlert.getButtonTypes().setAll(ButtonType.YES, ButtonType.NO);
			Optional<ButtonType> result = confirmAlert.showAndWait();
			if (result.isEmpty() || result.get() != ButtonType.YES) {
				genomeSelectorComboBox.setValue(MagDbItem.MARKER2);
				updateParameterView();
				if (genomeSelectorStatusLabel != null)
					genomeSelectorStatusLabel.setText("");
				return;
			}
			// User chose Yes: start generation, show progress bar and status
			if (genomeSelectorStatusLabel != null)
				genomeSelectorStatusLabel.setText("Generating...");
			genomeSelectorProgressBar.setVisible(true);
			genomeSelectorProgressBar.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
			generateMarker4FilesIfNeeded(this::onMarker4GenerationComplete);
		});
		HBox genomeSelectorRow = new HBox(8, genomeSelectorLabel, genomeSelectorComboBox);
		genomeSelectorRow.setAlignment(Pos.CENTER_LEFT);
		genomeSelectorRow.setMinWidth(Region.USE_PREF_SIZE);
		genomeSelectorRow.setMaxWidth(Region.USE_PREF_SIZE);

		genomeSelectorProgressBar = new ProgressBar(0);
		genomeSelectorProgressBar.setVisible(false);
		genomeSelectorProgressBar.managedProperty().bind(genomeSelectorProgressBar.visibleProperty());
		genomeSelectorProgressBar.setPrefWidth(200);
		genomeSelectorProgressBar.setMaxWidth(200);
		genomeSelectorStatusLabel = new Label();
		genomeSelectorStatusLabel.setMinHeight(Label.USE_PREF_SIZE);
		genomeSelectorStatusLabel.setStyle("-fx-text-fill: gray;");
		genomeSelectorStatusLabel.visibleProperty().bind(genomeSelectorStatusLabel.textProperty().isNotEmpty());
		genomeSelectorStatusLabel.managedProperty().bind(genomeSelectorStatusLabel.visibleProperty());
		VBox genomeSelectorBox = new VBox(4, genomeSelectorRow, genomeSelectorStatusLabel, genomeSelectorProgressBar);

		genomeStopControls = new GenomeStopControls(genomeSelectorBox, this::updateParameterView);
		TitledPane searchSection = ParameterSection.create("Search", paramGrid);
		TitledPane genomeSection = ParameterSection.create("Genome selection", genomeStopControls);
		return new VBox(10, searchSection, genomeSection);
	}

	/**
	 * Quick check (on current thread): do Marker4.fasta and genomes-taxa.tsv exist for the selected MAG DB?
	 */
	private boolean marker4RequiredFilesExist() {
		if (magDatabasePanel == null)
			return false;
		MagDbItem selectedDb = magDatabasePanel.getSelectedMagDatabase();
		if (selectedDb == null)
			return false;
		File currentFile = selectedDb.getCurrentFile();
		if (currentFile == null)
			return false;
		File marker4File = new File(currentFile, "Marker4.fasta");
		File genomeTaxaFile = new File(currentFile, "genomes-taxa.tsv");
		return marker4File.exists() && genomeTaxaFile.exists();
	}

	/**
	 * Generates marker4 required files in a background thread (Marker4.fasta and genomes-taxa.tsv).
	 * Call this only after user confirmed "Generate now?". Calls onComplete with true/false when done.
	 */
	protected void generateMarker4FilesIfNeeded(Consumer<Boolean> onComplete) {
		new Thread(() -> {
			boolean available = false;
			try {
				if (magDatabasePanel == null) {
					Platform.runLater(() -> onComplete.accept(false));
					return;
				}
				MagDbItem selectedDb = magDatabasePanel.getSelectedMagDatabase();
				if (selectedDb == null) {
					Platform.runLater(() -> onComplete.accept(false));
					return;
				}
				File currentFile = selectedDb.getCurrentFile();
				if (currentFile == null) {
					Platform.runLater(() -> onComplete.accept(false));
					return;
				}
				File marker4File = new File(currentFile, "Marker4.fasta");
				if (!marker4File.exists()) {
					ensureMarker4Fasta(selectedDb, marker4File);
				}
				File genomeTaxaFile = new File(currentFile, "genomes-taxa.tsv");
				if (!genomeTaxaFile.exists()) {
					ensureGenomesTaxaFile(selectedDb, genomeTaxaFile);
				}
				available = marker4File.exists() && genomeTaxaFile.exists();
			} catch (Exception e) {
				LOGGER.warn("Marker4 file generation failed", e);
				available = false;
			}
			boolean result = available;
			Platform.runLater(() -> onComplete.accept(result));
		}).start();
	}

	/**
	 * Generates Marker4.fasta when missing by extracting the four marker categories from the original MAG DB.
	 */
	private void ensureMarker4Fasta(MagDbItem selectedDb, File marker4File) {
		File originalDbFolder = selectedDb.getOriginalDbFolder();
		if (originalDbFolder == null || !originalDbFolder.exists()) {
			LOGGER.debug("Cannot generate Marker4.fasta: original DB folder not available");
			return;
		}
		try {
			HapExtractor extractor = new HapExtractor();
			extractor.extractFourCategories(originalDbFolder, marker4File);
			if (marker4File.exists()) {
				LOGGER.info("Generated Marker4.fasta for selected MAG database: {}", marker4File.getAbsolutePath());
			} else {
				LOGGER.warn("Marker4.fasta was not written");
			}
		} catch (IOException e) {
			LOGGER.warn("Failed to generate Marker4.fasta", e);
		}
	}

	/**
	 * Derives genomes-taxa.tsv from the MAG DB original taxa file if present.
	 */
	private void ensureGenomesTaxaFile(MagDbItem selectedDb, File genomeTaxaFile) {
		try {
			Marker4ResourcePreparer.ensureGenomesTaxaTsv(selectedDb, genomeTaxaFile, null);
		} catch (IOException e) {
			LOGGER.debug("Could not derive genomes-taxa.tsv from original taxa file", e);
		}
	}

    /**
     * Called when marker4 file generation completes. Hides the progress bar; updates status label;
     * shows success or failure dialog; if failed, reverts the ComboBox to marker2.
     */
	protected void onMarker4GenerationComplete(Boolean available) {
		if (genomeSelectorProgressBar != null) {
			genomeSelectorProgressBar.setVisible(false);
			genomeSelectorProgressBar.setProgress(0);
		}
		if (Boolean.TRUE.equals(available)) {
			if (genomeSelectorStatusLabel != null)
				genomeSelectorStatusLabel.setText("Available");
			new Alert(AlertType.INFORMATION,
					"Generation completed successfully.\n\n4-markers is now available for the selected MAG database.")
					.showAndWait();
		} else {
			if (genomeSelectorStatusLabel != null)
				genomeSelectorStatusLabel.setText("Failed");
			new Alert(AlertType.WARNING, "Generation failed or was cancelled.\n\nReverting to 2-markers (rib_elon).")
					.showAndWait();
			genomeSelectorComboBox.setValue(MagDbItem.MARKER2);
			updateParameterView();
			if (genomeSelectorStatusLabel != null)
				genomeSelectorStatusLabel.setText("");
		}
	}
    
    
	private void applyGenomeCutToControls(DDAMagPfindParameters params) {
		if (params == null || genomeStopControls == null) {
			return;
		}
		genomeStopControls.apply(params.getGenomeSelectionStrategy(), params.getGenomeSelectionPsmCoverage(),
				params.getGenomeSelectionStepGuard(), params.getGenomeSelectionMaxGenomes());
		String warning = GenomeSelectionCut.unusedCoverageKeysWarning(params.getGenomeSelectionStrategy(),
				params.getGenomeSelectionPsmCoverage(), params.getGenomeSelectionStepGuard(),
				params.getGenomeSelectionMaxGenomes());
		if (warning != null && consolePanel != null) {
			consolePanel.appendConsoleText("WARNING: " + warning + "\n");
		}
	}


    @Override
    protected void startAnalysis() {
        try {
            consolePanel.appendConsoleText("Starting MAG pFind analysis...\n");
            System.out.println("DEBUG: startAnalysis called - MAG pFind workflow");
            
            // 1. Collect parameters from UI
            consolePanel.appendConsoleText("Collecting parameters from UI...\n");
            DDAMagPfindParameters analysisParams = collectParametersFromUI();
            if (analysisParams == null) {
                consolePanel.appendConsoleText("ERROR: Failed to collect parameters from UI.\n");
                LOGGER.error("Failed to collect parameters from UI in startAnalysis");
                return;
            }
            
            consolePanel.appendConsoleText("✓ Successfully collected parameters from UI\n");
            LOGGER.info("Successfully collected parameters from UI for MAG pFind workflow");
            
            // Store analysis parameters for viewReport
            this.currentAnalysisParams = analysisParams;
            
            // 2. Save parameters to file
            String outputDir = analysisParams.getResult();
            if (outputDir != null && !outputDir.trim().isEmpty()) {
                consolePanel.appendConsoleText("Saving parameters to file...\n");
                boolean paramsSaved = parameterIO.saveAnalysisParameters(outputDir, analysisParams);
                if (!paramsSaved) {
                    consolePanel.appendConsoleText("WARNING: Failed to save parameters to file. Analysis will continue.\n");
                    LOGGER.warn("Failed to save analysis parameters to file: {}", outputDir);
                } else {
                    consolePanel.appendConsoleText("✓ Parameters saved to: " + outputDir + "/mag_pfind_analysis_parameters.json\n");
                    LOGGER.info("Successfully saved analysis parameters to: {}", outputDir);
                }
                
                // Also save as last used parameters
                boolean lastParamsSaved = parameterIO.saveLastUsedParameters(analysisParams);
                if (lastParamsSaved) {
                    consolePanel.appendConsoleText("✓ Last used parameters saved\n");
                    LOGGER.info("Successfully saved last used parameters");
                } else {
                    consolePanel.appendConsoleText("WARNING: Failed to save last used parameters\n");
                    LOGGER.warn("Failed to save last used parameters");
                }
                
                // Save to preferences
                boolean prefsSaved = parameterIO.savePreferences(analysisParams);
                if (prefsSaved) {
                    consolePanel.appendConsoleText("✓ Preferences saved\n");
                    LOGGER.info("Successfully saved preferences");
                } else {
                    consolePanel.appendConsoleText("WARNING: Failed to save preferences\n");
                    LOGGER.warn("Failed to save preferences");
                }
            } else {
                consolePanel.appendConsoleText("WARNING: No output directory specified, skipping parameter save\n");
                LOGGER.warn("No output directory specified, skipping parameter save");
            }
            
            // 3. Create MetaResourceParameters (load from config file)
            consolePanel.appendConsoleText("Loading resource parameters from config...\n");
            MetaResourceIO resourceIO = new MetaResourceIO();
            MetaResourceParameters mrp = resourceIO.loadParameters();
            consolePanel.appendConsoleText("✓ Resource parameters loaded from config file\n");
            
            // 4. Create progress bars and status label
            consolePanel.appendConsoleText("Setting up progress tracking...\n");
            Label statusLabel = new Label("Ready to start analysis...");
            consolePanel.appendConsoleText("✓ Progress bars and status label initialized\n");
            
            // 5. Create and run DDAMagPfindTask - pass statusLabel directly to task (not through parameters)
            consolePanel.appendConsoleText("Creating MAG pFind task...\n");
			currentTask = new DDAMagPfindTask(analysisParams, mrp, consolePanel.getOverallProgressBar(),
					consolePanel.getCurrentTaskProgressBar(), statusLabel);
            consolePanel.appendConsoleText("✓ Task created successfully\n");
            
            // 7. Set up task callbacks
            consolePanel.appendConsoleText("Setting up task callbacks...\n");
            currentTask.messageProperty().addListener((obs, oldMsg, newMsg) -> {
                Platform.runLater(() -> {
                    if (newMsg != null) {
                        consolePanel.appendConsoleText("Current Task: " + newMsg + "\n");
                        consolePanel.updateCurrentTaskFromMessage(newMsg);
                        statusLabel.setText(newMsg);
                    }
                });
            });
            
            // Set up task completion callback to enable View Report button
            currentTask.setOnSucceeded(e -> {
                Platform.runLater(() -> {
                    // Check if the task actually succeeded by examining the result
                    try {
                        Boolean result = currentTask.get();
                        if (result != null && result) {
                            consolePanel.appendConsoleText("✓ Analysis completed successfully!\n");
                            consolePanel.enableViewReportButton();
                            if (analysisParams.getResult() != null) {
                                java.io.File resultDir = new java.io.File(analysisParams.getResult());
                                for (String note : GenomeSelectionCurveDialog.notes(resultDir)) {
                                    consolePanel.appendConsoleText(note + "\n");
                                }
                                GenomeSelectionCurveDialog.show(
                                        consolePanel.getScene() == null ? null : consolePanel.getScene().getWindow(),
                                        resultDir);
                            }
                        } else {
                            consolePanel.appendConsoleText("⚠ Analysis completed but may not have been fully successful.\n");
                        }
                    } catch (Exception ex) {
                        consolePanel.appendConsoleText("✗ Analysis failed: " + ex.getMessage() + "\n");
                    }
                    consolePanel.setButtonsEnabled(true, false, true);
                    consolePanel.stopStatusTimer(); // Stop the timer when task completes
                });
            });
            
            currentTask.setOnFailed(e -> {
                Platform.runLater(() -> {
                    consolePanel.appendConsoleText("✗ Analysis failed. Check console output for details.\n");
                    consolePanel.setButtonsEnabled(true, false, false);
                    consolePanel.stopStatusTimer(); // Stop the timer when task fails
                });
            });
            
            consolePanel.appendConsoleText("✓ Task callbacks configured\n");
            
            // 8. Run task in background thread
            consolePanel.appendConsoleText("Starting task execution...\n");
            Thread taskThread = new Thread(currentTask);
            taskThread.setDaemon(true);
            taskThread.start();
            
            consolePanel.appendConsoleText("✓ Analysis task started successfully.\n");
            LOGGER.info("MAG pFind analysis task started successfully");
            
        } catch (Exception e) {
            String errorMsg = "ERROR: Failed to start analysis: " + e.getMessage();
            consolePanel.appendConsoleText(errorMsg + "\n");
            LOGGER.error("Failed to start MAG pFind analysis", e);
            e.printStackTrace();
        }
    }

    @Override
    protected void stopAnalysis() {
        Alert alert = new Alert(AlertType.CONFIRMATION);
        alert.setTitle("Stop Analysis");
        alert.setHeaderText("Are you sure you want to stop the analysis?");
        alert.setContentText("This action cannot be undone.");
        
        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            consolePanel.appendConsoleText("Stopping MAG pFind analysis...\n");
            LOGGER.info("stopAnalysis called - user confirmed stop");
            
            // Force stop the running task if it exists
            if (currentTask != null && currentTask.isRunning()) {
                consolePanel.appendConsoleText("Force stopping MAG pFind task...\n");
                currentTask.forceStop();
                consolePanel.appendConsoleText("MAG pFind task stop requested.\n");
            } else {
                consolePanel.appendConsoleText("No running MAG pFind task to stop.\n");
            }
            
            // Unbind progress bars to prevent memory leaks
            consolePanel.getOverallProgressBar().progressProperty().unbind();
            consolePanel.getCurrentTaskProgressBar().progressProperty().unbind();
            
            consolePanel.setButtonsEnabled(true, false, false);
            consolePanel.stopStatusTimer();
            consolePanel.getOverallProgressBar().setProgress(0);
            consolePanel.getCurrentTaskProgressBar().setProgress(0);
            consolePanel.setCurrentTaskLabel("Current Task: None");
        } else {
            LOGGER.info("stopAnalysis cancelled by user");
        }
    }


    private void updateMetadataTableFromIOPanel() {
        if (ioPanel == null || metadataPanel == null) {
            System.out.println("DEBUG: updateMetadataTableFromIOPanel called but some components are null - UI not initialized yet");
            return;
        }
        
        ObservableList<MetaPilotIOPanelFX.ExperimentRow> experiments = ioPanel.getExperimentData();
        metadataPanel.updateMetadataFromIOPanel(experiments);
    }

    private void updateMetadataTable() {
        if (metadataPanel == null || ioPanel == null) {
            System.out.println("DEBUG: updateMetadataTable called but metadata components are null - UI not initialized yet");
            return;
        }
        
        ObservableList<MetaPilotIOPanelFX.ExperimentRow> fileRows = ioPanel.getExperimentData();
        if (fileRows.isEmpty()) return;
        
        if (quantModeGroup != null && quantModeGroup.getSelectedToggle() != null) {
            RadioButton selected = (RadioButton) quantModeGroup.getSelectedToggle();
            String mode = selected.getText();
            boolean hasLabels = isobaricPanel.hasLabels();
            
            metadataPanel.updateMetadataForQuantMode(mode, hasLabels, fileRows, isobaricPanel.getIsobaricTableData());
        }
    }

    private void loadEnzymes() {
        enzymes.addAll(PFindEnzymes.names());
    }
    

    @Override
    protected void updateParameterView() {
        if (consolePanel == null) {
            System.out.println("DEBUG: updateParameterView called but consolePanel is null - UI not initialized yet");
            return;
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append("=== Analysis Parameters ===\n\n");
        
        // Database settings
        sb.append("Database Settings:\n");
        if (magDatabasePanel != null) {
            MagDbItem selectedDb = magDatabasePanel.getSelectedMagDatabase();
            if (selectedDb != null) {
                sb.append("  MAG Database: ").append(selectedDb.getCatalogueID()).append("\n");
            }
            MagVersion selectedVersion = magDatabasePanel.getSelectedMagVersion();
            if (selectedVersion != null) {
                sb.append("  MAG Version: ").append(selectedVersion.getCatalogueVersion()).append("\n");
            }
            sb.append("  Append Host DB: ").append(magDatabasePanel.isAppendHostDb()).append("\n");
            if (magDatabasePanel.isAppendHostDb() && magDatabasePanel.getHostDatabase() != null && !magDatabasePanel.getHostDatabase().isEmpty()) {
                sb.append("  Host Database: ").append(magDatabasePanel.getHostDatabase()).append("\n");
            }
        }
        sb.append("\n");
        
        // Enzyme settings
        sb.append("Enzyme Settings:\n");
        if (enzymeComboBox != null) {
            sb.append("  Enzyme: ").append(enzymeComboBox.getValue()).append("\n");
        }
        if (missedCleavagesSpinner != null) {
            sb.append("  Missed Cleavages: ").append(missedCleavagesSpinner.getValue()).append("\n");
        }
        if (digestionModeComboBox != null) {
            sb.append("  Digestion Mode: ").append(digestionModeComboBox.getValue()).append("\n");
        }
        sb.append("\n");
        
        // Additional parameters
        sb.append("Additional Parameters:\n");
        if (threadsComboBox != null) {
            sb.append("  Threads: ").append(threadsComboBox.getValue()).append("\n");
        }
        if (ms2ScanModeComboBox != null) {
            sb.append("  MS2 Scan Mode: ").append(ms2ScanModeComboBox.getValue()).append("\n");
        }
        if (searchModeComboBox != null) {
            sb.append("  Search mode: ").append(searchModeComboBox.getValue()).append("\n");
        }
        if (genomeSelectorComboBox != null) {
            sb.append("  Marker set: ").append(genomeSelectorComboBox.getValue()).append("\n");
        }
        if (genomeStopControls != null) {
            sb.append("  When to stop adding genomes: ").append(genomeStopControls.summary()).append("\n");
        }
        if (generateSampleSpecificDBCheckBox != null) {
            sb.append("  Generate Sample-specific DB: ").append(generateSampleSpecificDBCheckBox.isSelected()).append("\n");
        }
        if (spectraClusteringCheckBox != null) {
            sb.append("  Spectra Clustering: ").append(spectraClusteringCheckBox.isSelected()).append("\n");
        }
        sb.append("\n");
        
        // Quantitative mode
        sb.append("Quantitative Mode:\n");
        if (quantModeGroup != null && quantModeGroup.getSelectedToggle() != null) {
            RadioButton selected = (RadioButton) quantModeGroup.getSelectedToggle();
            sb.append("  Mode: ").append(selected.getText()).append("\n");
            
            if (selected.getText().contains("Isobaric") && isobaricPanel != null) {
                sb.append("  Isobaric Type: ").append(isobaricPanel.getSelectedIsobaricType()).append("\n");
            }
        }
        sb.append("\n");
        
        if (pfindModificationsPanel != null) {
            sb.append("Modifications:\n");
            sb.append("  Fixed: ").append(pfindModificationsPanel.getFixedModifications().toString()).append("\n");
            sb.append("  Variable: ").append(pfindModificationsPanel.getVariableModifications().toString()).append("\n");
            sb.append("\n");
        }
        
        consolePanel.setParameterText(sb.toString());
    }


    
    private static final Logger LOGGER = LogManager.getLogger(MetaPilotDdaMagPfindPanel.class);
    
    /**
     * Collect all parameters from the UI into a parameters object
     */
    @Override
	protected DDAMagPfindParameters collectParametersFromUI() {
		try {
			consolePanel.appendConsoleText("Collecting parameters from UI...\n");
			LOGGER.info("Starting parameter collection from UI for MAG pFind workflow");

			// Validate inputs first
			consolePanel.appendConsoleText("Validating UI inputs...\n");
			LOGGER.info("Validating UI inputs...");
			if (!validateInputs()) {
				consolePanel.appendConsoleText("ERROR: Input validation failed\n");
				LOGGER.error("Input validation failed");
				return null;
			}
			consolePanel.appendConsoleText("✓ Input validation passed\n");
			LOGGER.info("Input validation passed");

			// Collect experiment data from ioPanel
			consolePanel.appendConsoleText("Collecting experiment data from IO panel...\n");
			LOGGER.info("Collecting experiment data from IO panel...");
			ObservableList<ExperimentRow> fileRows = ioPanel.getExperimentData();
			consolePanel.appendConsoleText("Found " + fileRows.size() + " experiment rows\n");
			LOGGER.info("Found {} experiment rows", fileRows.size());

			if (fileRows.isEmpty()) {
				LOGGER.error("No experiment data found in IO panel");
				return null;
			}

			String[] rawFiles = new String[fileRows.size()];
			String[] expNames = new String[fileRows.size()];
			int[] fractions = new int[fileRows.size()];
			int[] replicates = new int[fileRows.size()];

			for (int i = 0; i < fileRows.size(); i++) {
				ExperimentRow row = fileRows.get(i);
				rawFiles[i] = row.getFilePath();
				expNames[i] = row.getExperimentName();
				// Get fraction from the IO panel, default to 1 if invalid
				try {
					fractions[i] = Integer.parseInt(row.getFraction());
					if (fractions[i] <= 0) {
						fractions[i] = 1; // Ensure positive fraction
					}
				} catch (NumberFormatException e) {
					fractions[i] = 1; // Default to 1 if not a valid integer
				}
				replicates[i] = 1; // Default replicate
				LOGGER.debug("Experiment {}: file={}, name={}, fraction={}", i, rawFiles[i], expNames[i], fractions[i]);
			}

			// Create MetaData object
			LOGGER.info("Creating MetaData object...");
			MetaData metaData = new MetaData(rawFiles, expNames, fractions, replicates);
			LOGGER.info("MetaData created successfully with {} raw files", rawFiles.length);

			// Collect basic parameters
			LOGGER.info("Collecting basic parameters...");
			String result = ioPanel.getOutputDirectory();
			LOGGER.info("Output directory: {}", result);

			MagDbItem selectedMagDb = magDatabasePanel.getSelectedMagDatabase();
			String microDb = selectedMagDb != null ? selectedMagDb.getCatalogueID() : "";
			LOGGER.info("Selected MAG database: {}", microDb);

			boolean appendHostDb = magDatabasePanel.isAppendHostDb();
			LOGGER.info("Append host DB: {}", appendHostDb);

			String hostDB = appendHostDb ? magDatabasePanel.getHostDatabase() : "";
			LOGGER.info("Host database: {}", hostDB);

			String enzyme = enzymeComboBox.getValue() != null ? enzymeComboBox.getValue() : "Trypsin";
			LOGGER.info("Enzyme: {}", enzyme);

			int missCleavages = missedCleavagesSpinner.getValue() != null ? missedCleavagesSpinner.getValue() : 2;
			LOGGER.info("Missed cleavages: {}", missCleavages);

			String digestMode = digestionModeComboBox.getValue() != null ? digestionModeComboBox.getValue()
					: "Specific";
			LOGGER.info("Digestion mode: {}", digestMode);

			int threadCount = threadsComboBox.getValue() != null ? threadsComboBox.getValue() : 4;
			LOGGER.info("Thread count: {}", threadCount);

			String ms2ScanMode = ms2ScanModeComboBox.getValue() != null ? ms2ScanModeComboBox.getValue() : "HCD-FTMS";
			LOGGER.info("MS2 scan mode: {}", ms2ScanMode);

			boolean reduceDb = generateSampleSpecificDBCheckBox != null ? generateSampleSpecificDBCheckBox.isSelected()
					: false;
			LOGGER.info("Generate sample-specific DB: {}", reduceDb);

			boolean spectraCluster = spectraClusteringCheckBox != null ? spectraClusteringCheckBox.isSelected() : false;
			LOGGER.info("Spectra clustering: {}", spectraCluster);

			// Collect isobaric labeling information
			LOGGER.info("Collecting isobaric labeling information...");
			String[] labelTitles = new String[0];
			if (quantModeGroup != null && quantModeGroup.getSelectedToggle() != null) {
				RadioButton selected = (RadioButton) quantModeGroup.getSelectedToggle();
				LOGGER.info("Quantitative mode: {}", selected.getText());

				if (selected.getText().contains("Isobaric") && isobaricPanel != null && isobaricPanel.hasLabels()) {
					ObservableList<IsobaricLabelingPanel.IsobaricLabelRow> isoLabels = isobaricPanel
							.getIsobaricTableData();
					labelTitles = new String[isoLabels.size()];
					for (int i = 0; i < isoLabels.size(); i++) {
						labelTitles[i] = isoLabels.get(i).getLabelName();
					}
					LOGGER.info("Found {} isobaric labels", labelTitles.length);
				}
			}

			// Set label titles in metadata
			metaData.setLabelTitle(labelTitles);

			if (metadataPanel != null) {
				metadataPanel.applyTo(metaData);
			}

			// Create DDAMagPfindParameters with required constructor parameters
			LOGGER.info("Creating DDAMagPfindParameters object...");
			DDAMagPfindParameters analysisParams = new DDAMagPfindParameters(
					uk.ac.quadram.metapilot.workflow.WorkflowType.DDA_MAG_PFIND.getAnalysisType(), metaData, result,
					microDb, appendHostDb, hostDB, ms2ScanMode, threadCount);
			LOGGER.info("DDAMagPfindParameters object created successfully");

			// Set additional parameters
			LOGGER.info("Setting additional parameters...");
			analysisParams.setEnzyme(enzyme);
			analysisParams.setMissCleavages(missCleavages);
			analysisParams.setDigestMode(digestMode);
			analysisParams.setReduceDb(reduceDb);
			analysisParams.setSpectraCluster(spectraCluster);
			analysisParams.setFlashLfqNormalize(
					intensityNormalizationCheckBox == null || intensityNormalizationCheckBox.isSelected());
			analysisParams.setFlashLfqMbr(matchBetweenRunsCheckBox == null || matchBetweenRunsCheckBox.isSelected());
			String genomeSelectorMode = genomeSelectorComboBox != null && genomeSelectorComboBox.getValue() != null
					? genomeSelectorComboBox.getValue()
					: MagDbItem.MARKER2;
			analysisParams.setGenomeSelectorMode(genomeSelectorMode);
			LOGGER.info("Genome selection: {}", genomeSelectorMode);

			String genomeSelectionStrategy = genomeStopControls != null ? genomeStopControls.strategy()
					: MarkerGenomeSelector.KNEE_MODE_FOCUS;
			analysisParams.setGenomeSelectionStrategy(genomeSelectionStrategy);
			if (genomeStopControls != null) {
				analysisParams.setGenomeSelectionPsmCoverage(genomeStopControls.psmCoverage());
				analysisParams.setGenomeSelectionStepGuard(genomeStopControls.stepGuard());
				analysisParams.setGenomeSelectionMaxGenomes(genomeStopControls.maxGenomes());
			}
			LOGGER.info("Genome selection strategy: {}", genomeSelectionStrategy);

			// Search mode: open vs closed (only closed writes fixmod/selectmod in pFind.cfg)
			boolean openSearch = searchModeComboBox != null && "Open search".equals(searchModeComboBox.getValue());
			if (analysisParams.getOsp() != null) {
				analysisParams.getOsp().setOpenSearch(openSearch);
			}
			LOGGER.info("Search mode: {}", openSearch ? "Open search" : "Closed search");

			// Get MAG database version
			String magDbVersion = "";
			if (selectedMagDb != null && selectedMagDb.getVersionList() != null
					&& !selectedMagDb.getVersionList().isEmpty()) {
				magDbVersion = selectedMagDb.getVersionList().get(0).getCatalogueVersion();
			}
			LOGGER.info("MAG database version: {}", magDbVersion);

			// Set MAG-specific fields
			analysisParams.setMagDbCatalogueId(microDb);
			analysisParams.setMagDbVersion(magDbVersion);

			// Set the used version on the MagDbItem
			MagVersion selectedVersion = magDatabasePanel.getSelectedMagVersion();
			if (selectedVersion != null && selectedMagDb != null) {
				selectedMagDb.setUsedVersion(selectedVersion);
				LOGGER.info("Set used version on MagDbItem: {}", selectedVersion.getCatalogueVersion());
			}

			analysisParams.setMagDbItem(selectedMagDb); // Store the complete MagDbItem

			// Get quantitative mode
			String quanMode = "Label-Free";
			if (quantModeGroup != null && quantModeGroup.getSelectedToggle() != null) {
				RadioButton selected = (RadioButton) quantModeGroup.getSelectedToggle();
				quanMode = selected.getText();
			}
			LOGGER.info("Quantitative mode: {}", quanMode);

			// Set modifications
			analysisParams.setFixedModifications(new ArrayList<>(pfindModificationsPanel.getFixedModifications()));
			analysisParams
					.setVariableModifications(new ArrayList<>(pfindModificationsPanel.getVariableModifications()));
			LOGGER.info("Modifications set - Fixed: {}, Variable: {}",
					pfindModificationsPanel.getFixedModifications().size(),
					pfindModificationsPanel.getVariableModifications().size());

			// Set quantitative mode
			analysisParams.setQuantitativeMode(quanMode);

			// Set isobaric labeling
			boolean isobaricMode = quanMode.contains("Isobaric") && isobaricPanel != null;
			String selectedIsobaricType = isobaricMode ? isobaricPanel.getSelectedIsobaricType() : null;
			analysisParams.setIsobaricType(isobaricMode
					? (selectedIsobaricType != null ? selectedIsobaricType : quanMode)
					: "");
			List<String[]> isobaricDataArray = new ArrayList<>();
			if (isobaricMode) {
				for (IsobaricLabelingPanel.IsobaricLabelRow row : isobaricPanel.getIsobaricTableData()) {
					isobaricDataArray.add(row.toArray());
				}
			}
			analysisParams.setIsobaricTableData(isobaricDataArray);

			// Set isotopic labeling
			analysisParams.setLightLabels(new ArrayList<>()); // TODO: Get from isotopic labeling panel
			analysisParams.setMediumLabels(new ArrayList<>()); // TODO: Get from isotopic labeling panel
			analysisParams.setHeavyLabels(new ArrayList<>()); // TODO: Get from isotopic labeling panel

			// Set experiment data - convert JavaFX rows to String arrays
			List<String[]> experimentArrays = new ArrayList<>();
			for (ExperimentRow row : fileRows) {
				experimentArrays.add(row.toArray());
			}
			analysisParams.setExperimentData(experimentArrays);

			if (metadataPanel != null) {
				List<String[]> metadataArrays = new ArrayList<>();
				for (var row : metadataPanel.getMetadataTableData()) {
					metadataArrays.add(row.toArray());
				}
				analysisParams.setMetadataTableData(metadataArrays);
			}

			analysisParams.getPangenomeVariantSettings().copyFrom(pangenomeVariantSettings);
			analysisParams.setUndecidableToleranceDa(undecidableToleranceDa);

			consolePanel.appendConsoleText("✓ Successfully collected parameters from UI\n");
			LOGGER.info("Successfully collected parameters from UI for MAG pFind workflow");
			return analysisParams;

		} catch (Exception e) {
			String errorMsg = "ERROR: Failed to collect parameters from UI: " + e.getMessage();
			consolePanel.appendConsoleText(errorMsg + "\n");
			LOGGER.error("Failed to collect parameters from UI: " + e.getMessage(), e);
			return null;
		}
	}
    
    /**
     * Convert digestion mode string to integer representation
     */
    private int getDigestModeInt(String digestMode) {
        switch (digestMode) {
            case "Specific": return 1;
            case "Semi free N-term": return 2;
            case "Semi free C-term": return 3;
            case "Semi specific": return 4;
            case "Unspecific": return 5;
            case "None": return 6;
            default: return 1;
        }
    }
    
    /**
     * Validate inputs before starting analysis
     */
    private boolean validateInputs() {
        LOGGER.info("Starting input validation for MAG pFind workflow");
        
        // Check experiment data
        if (ioPanel == null) {
            LOGGER.error("IO panel is null");
            showError("Validation Error", "IO panel is not initialized.");
            return false;
        }
        
        if (ioPanel.getExperimentData().isEmpty()) {
            LOGGER.error("No experiment data found in IO panel");
            showError("Validation Error", "Please add at least one experiment.");
            return false;
        }
        LOGGER.info("Experiment data validation passed: {} experiments found", ioPanel.getExperimentData().size());
        
        // Check output directory
        String outputDir = ioPanel.getOutputDirectory();
        if (outputDir == null || outputDir.trim().isEmpty()) {
            LOGGER.error("Output directory is empty or null");
            showError("Validation Error", "Please select an output directory.");
            return false;
        }
        LOGGER.info("Output directory validation passed: {}", outputDir);
        
        // Check MAG database selection using reusable component
        if (magDatabasePanel == null) {
            LOGGER.error("MAG database panel is null");
            showError("Validation Error", "MAG database panel is not initialized.");
            return false;
        }
        
        if (!magDatabasePanel.validateSelection()) {
            String errorMsg = magDatabasePanel.getValidationErrorMessage();
            LOGGER.error("MAG database validation failed: {}", errorMsg);
            showError("Validation Error", errorMsg);
            return false;
        }
        
        MagDbItem selectedMagDb = magDatabasePanel.getSelectedMagDatabase();
        MagVersion selectedVersion = magDatabasePanel.getSelectedMagVersion();
        LOGGER.info("MAG database validation passed: {} (version: {})", 
            selectedMagDb.getCatalogueID(), selectedVersion.getCatalogueVersion());
        
        // Check enzyme selection
        if (enzymeComboBox == null) {
            LOGGER.error("Enzyme combo box is null");
            showError("Validation Error", "Enzyme selection is not initialized.");
            return false;
        }
        
        String selectedEnzyme = enzymeComboBox.getValue();
        if (selectedEnzyme == null) {
            LOGGER.error("No enzyme selected");
            showError("Validation Error", "Please select an enzyme.");
            return false;
        }
        LOGGER.info("Enzyme validation passed: {}", selectedEnzyme);
        
        LOGGER.info("All input validation checks passed successfully");
        return true;
    }
    
    /**
     * Show error dialog
     */
    
    /**
     * Save parameters to a JSON file
     */
    private boolean saveParametersToFile(DDAMagPfindParameters parameters, String outputDir) {
        try {
            if (parameters == null || outputDir == null || outputDir.trim().isEmpty()) {
                LOGGER.warn("Cannot save parameters: parameters or output directory is null/empty");
                return false;
            }
            
            File outputFile = new File(outputDir, "mag_pfind_parameters.json");
            JSONObject json = new JSONObject();
            
            // Header information
            json.put("workflow", uk.ac.quadram.metapilot.workflow.WorkflowType.DDA_MAG_PFIND.getAnalysisType());
            json.put("version", "1.0");
            json.put("generated_at", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
            
            // Basic parameters
            json.put("output_directory", outputDir);
            json.put("mag_database", parameters.getMicroDb());
            json.put("mag_database_version", parameters.getMagDbVersion());
            json.put("append_host_db", parameters.isAppendHostDb());
            json.put("host_database", parameters.getHostDB());
            
            // Enzyme settings
            json.put("enzyme", parameters.getEnzyme());
            json.put("missed_cleavages", parameters.getMissCleavages());
            json.put("digestion_mode", parameters.getDigestMode());
            
            // Additional parameters
            json.put("threads", parameters.getThreadCount());
            json.put("ms2_scan_mode", parameters.getMs2ScanMode());
            json.put("generate_sample_specific_db", parameters.isReduceDb());
            
            // Quantitative mode
            json.put("quantitative_mode", parameters.getQuantitativeMode());
            
            // Modifications
            JSONArray fixedMods = new JSONArray();
            if (parameters.getFixMods() != null) {
                for (String mod : parameters.getFixMods()) {
                    fixedMods.put(mod);
                }
            }
            json.put("fixed_modifications", fixedMods);
            
            JSONArray varMods = new JSONArray();
            if (parameters.getVariMods() != null) {
                for (String mod : parameters.getVariMods()) {
                    varMods.put(mod);
                }
            }
            json.put("variable_modifications", varMods);
            
            // Experiment data
            if (parameters.getMetadata() != null) {
                JSONArray experiments = new JSONArray();
                String[] rawFiles = parameters.getMetadata().getRawFiles();
                String[] expNames = parameters.getMetadata().getExpNames();
                if (rawFiles != null && expNames != null) {
                    for (int i = 0; i < rawFiles.length; i++) {
                        JSONObject exp = new JSONObject();
                        exp.put("raw_file", rawFiles[i]);
                        exp.put("experiment_name", i < expNames.length ? expNames[i] : "");
                        experiments.put(exp);
                    }
                }
                json.put("experiments", experiments);
            }
            
            // Write to file
            try (FileWriter writer = new FileWriter(outputFile)) {
                writer.write(json.toString(2)); // Pretty print with 2 spaces
            }
            
            LOGGER.info("Successfully saved MAG pFind parameters to: " + outputFile.getAbsolutePath());
            return true;
            
        } catch (Exception e) {
            LOGGER.error("Failed to save parameters to file: " + e.getMessage(), e);
            return false;
        }
    }
    
    /**
     * Load last used parameters and apply them to the UI
     */
    @Override
    protected void loadLastUsedParameters() {
        // Check if parameters have already been loaded from an external file
        // If so, skip loading last used parameters to avoid overwriting
        if (parametersLoadedFromFile) {
            System.out.println("DEBUG: Skipping loadLastUsedParameters() - parameters already loaded from file");
            consolePanel.appendConsoleText("Skipping last used parameters - using loaded file parameters\n");
            return;
        }
        
        try {
            consolePanel.appendConsoleText("Loading last used parameters...\n");
            DDAMagPfindParameters params = (DDAMagPfindParameters) parameterIO.loadLastUsedParameters();
            if (params != null) {
                applyParametersToUI(params);
                consolePanel.appendConsoleText("✓ Successfully loaded last used parameters\n");
                LOGGER.info("Loaded last used parameters for DDA MAG pFind workflow");
                
                // Also apply experiment data to the IO panel if available - convert String arrays back to JavaFX rows
                if (params.getExperimentData() != null && !params.getExperimentData().isEmpty()) {
                    List<ExperimentRow> experimentRows = new ArrayList<>();
                    for (String[] data : params.getExperimentData()) {
                        experimentRows.add(ExperimentRow.fromArray(data));
                    }
                    ioPanel.setExperimentData(experimentRows);
                    consolePanel.appendConsoleText("Applied " + params.getExperimentData().size() + " experiment rows to IO panel\n");
                    LOGGER.info("Applied {} experiment rows to IO panel", params.getExperimentData().size());
                }
                
                // Apply output directory if available
                if (params.getResult() != null && !params.getResult().trim().isEmpty()) {
                    ioPanel.setOutputDirectory(params.getResult());
                    consolePanel.appendConsoleText("Applied output directory: " + params.getResult() + "\n");
                    LOGGER.info("Applied output directory: {}", params.getResult());
                }
                
                // Update metadata table after loading parameters
                Platform.runLater(() -> {
                    updateMetadataTable();
                    updateParameterView();
                });
            } else {
                consolePanel.appendConsoleText("No previous parameters found, creating defaults\n");
                LOGGER.info("No parameters loaded from file, creating defaults");
                DDAMagPfindParameters defaultParams = new DDAMagPfindParameters();
                applyParametersToUI(defaultParams);
                consolePanel.appendConsoleText("✓ Default parameters loaded into UI\n");
                LOGGER.info("Applied default parameters to UI successfully");
            }
        } catch (Exception e) {
            String errorMsg = "WARNING: Failed to load last used parameters: " + e.getMessage();
            consolePanel.appendConsoleText(errorMsg + "\n");
            LOGGER.warn("Failed to load last used MAG pFind parameters: " + e.getMessage(), e);
            // Continue with default UI state
        }
    }
    
    /**
     * Apply parameters to the UI components
     */
    @Override
    protected void applyParametersToUI(DDAMagPfindParameters params) {
        try {
            consolePanel.appendConsoleText("Applying parameters to UI...\n");
            if (params == null) {
                consolePanel.appendConsoleText("WARNING: No parameters to apply\n");
                LOGGER.warn("No parameters to apply to UI");
                return;
            }

        pangenomeVariantSettings.copyFrom(params.getPangenomeVariantSettings());
        undecidableToleranceDa = params.getUndecidableToleranceDa();
        
        // Apply experiment data to IO panel if available - convert String arrays back to JavaFX rows
        if (params.getExperimentData() != null && !params.getExperimentData().isEmpty()) {
            List<ExperimentRow> experimentRows = new ArrayList<>();
            for (String[] data : params.getExperimentData()) {
                experimentRows.add(ExperimentRow.fromArray(data));
            }
            ioPanel.setExperimentData(experimentRows);
            consolePanel.appendConsoleText("Applied " + params.getExperimentData().size() + " experiment rows to IO panel\n");
            LOGGER.info("Applied {} experiment rows to IO panel", params.getExperimentData().size());
        } else if (params.getMetadata() != null) {
            // Fallback: Apply metadata to IO panel if experiment data is not available
            MetaData metadata = params.getMetadata();
            String[] rawFiles = metadata.getRawFiles();
            String[] expNames = metadata.getExpNames();
            
            if (rawFiles != null && expNames != null && rawFiles.length > 0) {
                ObservableList<MetaPilotIOPanelFX.ExperimentRow> experimentRows = FXCollections.observableArrayList();
                for (int i = 0; i < rawFiles.length; i++) {
                    if (rawFiles[i] != null && !rawFiles[i].trim().isEmpty()) {
                        experimentRows.add(new MetaPilotIOPanelFX.ExperimentRow(rawFiles[i], expNames[i]));
                    }
                }
                ioPanel.setExperimentData(experimentRows);
                LOGGER.info("Applied metadata with {} raw files to IO panel", rawFiles.length);
            }
        }
        
        // Apply output directory if available
        if (params.getResult() != null && !params.getResult().trim().isEmpty()) {
            ioPanel.setOutputDirectory(params.getResult());
            consolePanel.appendConsoleText("Applied output directory: " + params.getResult() + "\n");
            LOGGER.info("Applied output directory: {}", params.getResult());
        }
        
        // Apply basic settings that don't depend on file paths
        if (params.getEnzyme() != null && enzymeComboBox != null) {
            enzymeComboBox.setValue(params.getEnzyme());
        }
        if (missedCleavagesSpinner != null) {
            missedCleavagesSpinner.getValueFactory().setValue(params.getMissCleavages());
        }
        if (params.getDigestModeString() != null && digestionModeComboBox != null) {
            digestionModeComboBox.setValue(params.getDigestModeString());
        }
        if (threadsComboBox != null) {
            threadsComboBox.setValue(params.getThreadCount());
        }
        if (params.getMs2ScanMode() != null && ms2ScanModeComboBox != null) {
            ms2ScanModeComboBox.setValue(params.getMs2ScanMode());
        }
        if (generateSampleSpecificDBCheckBox != null) {
            generateSampleSpecificDBCheckBox.setSelected(params.isReduceDb());
        }
        if (spectraClusteringCheckBox != null) {
            spectraClusteringCheckBox.setSelected(params.isSpectraCluster());
        }
        if (intensityNormalizationCheckBox != null) {
            intensityNormalizationCheckBox.setSelected(params.isFlashLfqNormalize());
        }
        if (matchBetweenRunsCheckBox != null) {
            matchBetweenRunsCheckBox.setSelected(params.isFlashLfqMbr());
        }
        if (params.getGenomeSelectorMode() != null && genomeSelectorComboBox != null) {
            suppressMarker4CheckOnLoad = true;
            try {
                genomeSelectorComboBox.setValue(params.getGenomeSelectorMode());
            } finally {
                suppressMarker4CheckOnLoad = false;
            }
        }
        applyGenomeCutToControls(params);
        if (searchModeComboBox != null && params.getOsp() != null) {
            searchModeComboBox.setValue(params.getOsp().isOpenSearch() ? "Open search" : "Closed search");
        }

        // Apply database settings using reusable component
        if (magDatabasePanel != null) {
            if (params.getMagDbCatalogueId() != null) {
                // Find and select the matching MAG database
                for (MagDbItem item : magDatabasePanel.getAvailableMagDatabases()) {
                    if (item.getCatalogueID().equals(params.getMagDbCatalogueId())) {
                        magDatabasePanel.setSelectedMagDatabase(item);
                        
                        // Also apply version selection if available
                        if (params.getMagDbVersion() != null) {
                            for (MagVersion version : magDatabasePanel.getSelectedMagDatabase().getVersionList()) {
                                if (version.getCatalogueVersion().equals(params.getMagDbVersion())) {
                                    magDatabasePanel.setSelectedMagVersion(version);
                                    LOGGER.info("Applied version selection: {}", version.getCatalogueVersion());
                                    break;
                                }
                            }
                        }
                        break;
                    }
                }
            }
            magDatabasePanel.setAppendHostDb(params.isAppendHostDb());
            if (params.getHostDB() != null) {
                magDatabasePanel.setHostDatabase(params.getHostDB());
            }
        }
        
        // Apply modifications
        if (pfindModificationsPanel != null) {
            pfindModificationsPanel.setFixedModifications(params.getFixedModifications());
            pfindModificationsPanel.setVariableModifications(params.getVariableModifications());
            LOGGER.info("Applied modifications to pFind modifications panel");
        }
        
        // Apply quantitative mode settings
        if (params.getQuantitativeMode() != null && quantModeGroup != null) {
            String mode = params.getQuantitativeMode();
            if (mode.contains("Isobaric")) {
                // Find and select the isobaric radio button
                for (Toggle toggle : quantModeGroup.getToggles()) {
                    if (toggle instanceof RadioButton && ((RadioButton) toggle).getText().contains("Isobaric")) {
                        quantModeGroup.selectToggle(toggle);
                        break;
                    }
                }
            } else {
                // Find and select the label-free radio button
                for (Toggle toggle : quantModeGroup.getToggles()) {
                    if (toggle instanceof RadioButton && ((RadioButton) toggle).getText().contains("Label-free")) {
                        quantModeGroup.selectToggle(toggle);
                        break;
                    }
                }
            }
            setLabelFreeQuantOptionsEnabled(mode == null || !mode.contains("Isobaric"));
        }
        
        // Apply isobaric type if available
        if (params.getIsobaricType() != null && isobaricPanel != null) {
            isobaricPanel.setSelectedIsobaricType(params.getIsobaricType());
            LOGGER.info("Applied isobaric type: {}", params.getIsobaricType());
        }
        
        // Apply isobaric table data if available - convert String arrays back to JavaFX rows
        if (params.getIsobaricTableData() != null && !params.getIsobaricTableData().isEmpty() && isobaricPanel != null) {
            List<uk.ac.quadram.metapilot.task.common.gui.IsobaricLabelingPanel.IsobaricLabelRow> isobaricRows = new ArrayList<>();
            for (String[] data : params.getIsobaricTableData()) {
                isobaricRows.add(uk.ac.quadram.metapilot.task.common.gui.IsobaricLabelingPanel.IsobaricLabelRow.fromArray(data));
            }
            isobaricPanel.setIsobaricTableData(isobaricRows);
            LOGGER.info("Applied {} isobaric table rows", params.getIsobaricTableData().size());
        }
        
        // Apply metadata table data if available - convert String arrays back to JavaFX rows
        // Use setMetadataTableDataWithColumns to add columns (Condition, Age, Gender, etc.) for loaded data
        if (params.getMetadataTableData() != null && !params.getMetadataTableData().isEmpty() && metadataPanel != null) {
            List<uk.ac.quadram.metapilot.task.dda.igc.gui.MetaPilotDdaIgcMaxQuantPanel.MetadataRow> metadataRows = new ArrayList<>();
            for (String[] data : params.getMetadataTableData()) {
                metadataRows.add(uk.ac.quadram.metapilot.task.dda.igc.gui.MetaPilotDdaIgcMaxQuantPanel.MetadataRow.fromArray(data));
            }
            metadataPanel.setMetadataTableDataWithColumns(metadataRows);
            LOGGER.info("Applied {} metadata table rows with columns", params.getMetadataTableData().size());
        }
        
        // Update parameter view after applying parameters (do not call updateMetadataTable - it would reset columns)
        Platform.runLater(() -> updateParameterView());
        
        consolePanel.appendConsoleText("✓ Successfully applied parameters to UI\n");
        LOGGER.info("Successfully applied parameters to UI for MAG pFind workflow");
        
        } catch (Exception e) {
            String errorMsg = "ERROR: Failed to apply parameters to UI: " + e.getMessage();
            consolePanel.appendConsoleText(errorMsg + "\n");
            LOGGER.error("Failed to apply parameters to UI for MAG pFind workflow", e);
        }
    }
    
    /**
     * Load parameters from a specific analysis result directory
     */
    public void loadAnalysisParameters(String resultDirectory) {
        try {
            DDAMagPfindParameters params = (DDAMagPfindParameters) parameterIO.loadAnalysisParameters(resultDirectory);
            if (params != null) {
                applyParametersToUI(params);
                LOGGER.info("Loaded MAG pFind analysis parameters from {}", resultDirectory);
                consolePanel.appendConsoleText("✓ Loaded MAG pFind analysis parameters from " + resultDirectory + "\n");
            } else {
                LOGGER.warn("No parameters found in {}", resultDirectory);
                consolePanel.appendConsoleText("WARNING: No parameters found in " + resultDirectory + "\n");
            }
        } catch (Exception e) {
            LOGGER.error("Failed to load MAG pFind analysis parameters from " + resultDirectory, e);
            consolePanel.appendConsoleText("WARNING: Failed to load MAG pFind analysis parameters: " + e.getMessage() + "\n");
        }
    }
    
    /**
     * Get the parameter class for this workflow
     */
    @Override
    protected Class<DDAMagPfindParameters> getParameterClass() {
        return DDAMagPfindParameters.class;
    }

}
