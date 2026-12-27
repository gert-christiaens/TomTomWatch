package net.studioblueplanet.merge;

import net.studioblueplanet.generics.GitBuildInfo;
import net.studioblueplanet.logger.DebugLogger;
import net.studioblueplanet.settings.ConfigSettings;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * The Tools - Merge window: pick two GPX or TCX files, merge them, save the
 * result and optionally upload it to Strava.
 */
public class MergeDialog extends JDialog
{
    /** Sends a saved file to Strava */
    public interface Uploader
    {
        void upload(byte[] data, String dataType, String title, String sportType);
    }

    private static final String[]   SPORTS={"Ride", "VirtualRide", "Run", "TrailRun", "Walk", "Hike", "InlineSkate",
                                            "Swim", "AlpineSki", "Snowboard", "WeightTraining", "Workout"};

    private static File             lastDirectory;

    private final transient Uploader    uploader;
    private final JTextField            mainField   =new JTextField(40);
    private final JTextField            secondField =new JTextField(40);
    private final JTextField            shiftField  =new JTextField(10);
    private final JTextArea             notes       =new JTextArea(10, 40);
    private final JCheckBox             uploadBox   =new JCheckBox("Upload to Strava");
    private final JTextField            titleField  =new JTextField(40);
    private final JComboBox<String>     sportBox    =new JComboBox<>(SPORTS);
    private final JButton               mergeButton =new JButton("Merge and save...");

    private File                                mainFile;
    private File                                secondFile;
    private transient ActivityMerger.Selection  selection;

    public MergeDialog(Frame parent, Uploader uploader)
    {
        super(parent, "Merge activities", true);
        this.uploader=uploader;
        buildLayout();
        pack();
        setLocationRelativeTo(parent);
    }

    private void buildLayout()
    {
        JButton mainBrowse  =new JButton("Browse...");
        JButton secondBrowse=new JButton("Browse...");
        mainBrowse.addActionListener(event -> choose(true));
        secondBrowse.addActionListener(event -> choose(false));
        mainField.setEditable(false);
        secondField.setEditable(false);
        notes.setEditable(false);
        notes.setLineWrap(true);
        notes.setWrapStyleWord(true);
        notes.setFont(titleField.getFont());    // the text area default is monospaced
        titleField.setToolTipText("Leave empty to let Strava choose the title");
        notes.setText("Choose two recordings of the same workout. The main file wins where both have a value, "
                      +"and the merged file keeps its times.");

        JPanel panel=new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        addRow(panel, 0, "Main file:", mainField, mainBrowse);
        addRow(panel, 1, "Second file:", secondField, secondBrowse);
        addRow(panel, 2, "Time shift:", shiftField, new JLabel("added to the second file (h:mm:ss)"));
        addRow(panel, 3, "", new JScrollPane(notes), null);
        addRow(panel, 4, "", uploadBox, null);
        addRow(panel, 5, "Title:", titleField, null);
        addRow(panel, 6, "Sport:", sportBox, null);

        JButton cancel=new JButton("Cancel");
        cancel.addActionListener(event -> dispose());
        mergeButton.addActionListener(event -> mergeAndSave());
        mergeButton.setEnabled(false);
        uploadBox.addActionListener(event -> enableUploadFields());
        enableUploadFields();

        JPanel buttons=new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(cancel);
        buttons.add(mergeButton);

        getContentPane().add(panel, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
    }

    private static void addRow(JPanel panel, int row, String label, JComponent field, JComponent extra)
    {
        GridBagConstraints constraints=new GridBagConstraints();
        constraints.gridy   =row;
        constraints.insets  =new Insets(3, 3, 3, 3);
        constraints.anchor  =GridBagConstraints.WEST;
        constraints.gridx   =0;
        panel.add(new JLabel(label), constraints);
        constraints.gridx   =1;
        constraints.weightx =1;
        constraints.fill    =GridBagConstraints.HORIZONTAL;
        panel.add(field, constraints);
        if (extra!=null)
        {
            constraints.gridx   =2;
            constraints.weightx =0;
            constraints.fill    =GridBagConstraints.NONE;
            panel.add(extra, constraints);
        }
    }

    private void enableUploadFields()
    {
        titleField.setEnabled(uploadBox.isSelected());
        sportBox.setEnabled(uploadBox.isSelected());
    }

    private void choose(boolean main)
    {
        JFileChooser chooser=new JFileChooser(startDirectory());
        chooser.setFileFilter(new FileNameExtensionFilter("GPX or TCX files", "gpx", "tcx"));
        if (chooser.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION)
        {
            return;
        }
        File file=chooser.getSelectedFile();
        lastDirectory=file.getParentFile();
        if (main)
        {
            mainFile=file;
            mainField.setText(file.getAbsolutePath());
        }
        else
        {
            secondFile=file;
            secondField.setText(file.getAbsolutePath());
        }
        analyse();
    }

    private static File startDirectory()
    {
        if (lastDirectory!=null)
        {
            return lastDirectory;
        }
        return new File(ConfigSettings.getInstance().getStringValue("gpxFilePath"));
    }

    /** Reads both files once they are chosen and fills in the proposals */
    private void analyse()
    {
        selection=null;
        mergeButton.setEnabled(false);
        if (mainFile==null || secondFile==null)
        {
            return;
        }
        try
        {
            if (isSameFile(mainFile, secondFile))
            {
                notes.setText("Both fields name the same file. Choose a different second file.");
                return;
            }
            selection=ActivityMerger.prepare(ActivityFileReader.read(mainFile), ActivityFileReader.read(secondFile));
            Recording merged=ActivityMerger.merge(selection.main, selection.second, selection.shiftSeconds);
            shiftField.setText(ActivityMerger.formatShift(selection.shiftSeconds));
            notes.setText(String.join("\n", selection.notes));
            notes.setCaretPosition(0);
            proposeSport(MergeSport.stravaSport(merged));
            titleField.setText(proposedTitle(merged));
            mergeButton.setEnabled(true);
        }
        catch (IOException e)
        {
            notes.setText(e.getMessage());
            DebugLogger.error("Merge: "+e.getMessage());
        }
    }

    private void proposeSport(String sport)
    {
        sportBox.setSelectedItem(sport);
        if (!sport.equals(sportBox.getSelectedItem()))
        {
            // An override from stravaSportMap that is not in the standard list
            sportBox.addItem(sport);
            sportBox.setSelectedItem(sport);
        }
    }

    /** Empty lets Strava choose the title, matching the stravaTitleMode setting */
    private String proposedTitle(Recording merged)
    {
        if ("stravaDefault".equals(ConfigSettings.getInstance().getStringValue("stravaTitleMode")))
        {
            return "";
        }
        String date=DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault())
                                     .format(Instant.ofEpochSecond(merged.start()));
        return sportBox.getSelectedItem()+" "+date;
    }

    private void mergeAndSave()
    {
        try
        {
            long        shift   =ActivityMerger.parseShift(shiftField.getText());
            Recording   merged  =ActivityMerger.merge(selection.main, selection.second, shift);
            File        output  =chooseOutput(merged);
            if (output==null)
            {
                return;
            }
            String      dataType=output.getName().toLowerCase().endsWith(".gpx") ? "gpx" : "tcx";
            String      creator ="TomTomWatch "+GitBuildInfo.getInstance().getGitCommitDescription();
            byte[]      data    =dataType.equals("gpx") ? MergedActivityWriter.toGpx(merged, creator)
                                                        : MergedActivityWriter.toTcx(merged, creator);
            Files.write(output.toPath(), data);
            dispose();
            if (uploadBox.isSelected())
            {
                uploader.upload(data, dataType, titleField.getText().trim(), (String)sportBox.getSelectedItem());
            }
            else
            {
                JOptionPane.showMessageDialog(getParent(), "Merged file saved:\n"+output.getAbsolutePath());
            }
        }
        catch (IllegalArgumentException e)
        {
            showError(e.getMessage());
        }
        catch (IOException e)
        {
            showError("Could not save the file: "+e.getMessage());
        }
    }

    /** @return The file to write, or null when the user cancels or the choice is not allowed */
    private File chooseOutput(Recording merged) throws IOException
    {
        FileNameExtensionFilter tcx=new FileNameExtensionFilter("TCX file", "tcx");
        FileNameExtensionFilter gpx=new FileNameExtensionFilter("GPX file", "gpx");
        String                  extension=defaultExtension(merged);

        JFileChooser chooser=new JFileChooser(mainFile.getParentFile());
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.addChoosableFileFilter(tcx);
        if (merged.hasPositions())
        {
            chooser.addChoosableFileFilter(gpx);
        }
        chooser.setFileFilter(extension.equals("gpx") ? gpx : tcx);
        String name=mainFile.getName().replaceFirst("\\.[^.]*$", "");
        chooser.setSelectedFile(new File(mainFile.getParentFile(), name+"_merged."+extension));
        // Keep the proposed name's extension in step with the chosen file type
        chooser.addPropertyChangeListener(JFileChooser.FILE_FILTER_CHANGED_PROPERTY, event ->
        {
            String chosen=chooser.getFileFilter()==gpx ? "gpx" : "tcx";
            chooser.setSelectedFile(new File(chooser.getCurrentDirectory(), name+"_merged."+chosen));
        });

        if (chooser.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION)
        {
            return null;
        }
        File output=withExtension(chooser.getSelectedFile(), chooser.getFileFilter()==gpx ? "gpx" : "tcx");
        if (isSameFile(output, mainFile) || isSameFile(output, secondFile))
        {
            showError("Choose another name: the original files are never overwritten.");
            return null;
        }
        if (output.exists() && JOptionPane.showConfirmDialog(this, output.getName()+" already exists. Replace it?",
                                                             "Replace file", JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)
        {
            return null;
        }
        return output;
    }

    private void showError(String message)
    {
        DebugLogger.error("Merge: "+message);
        JOptionPane.showMessageDialog(this, message, "Merge", JOptionPane.ERROR_MESSAGE);
    }

    static boolean isSameFile(File a, File b) throws IOException
    {
        if (a.exists() && b.exists())
        {
            return Files.isSameFile(a.toPath(), b.toPath());
        }
        return a.getCanonicalFile().equals(b.getCanonicalFile());
    }

    /** TCX keeps power and points without position; otherwise GPX */
    static String defaultExtension(Recording merged)
    {
        return merged.hasPower() || !merged.hasPositions() ? "tcx" : "gpx";
    }

    static File withExtension(File file, String extension)
    {
        String lower=file.getName().toLowerCase();
        if (lower.endsWith(".gpx") || lower.endsWith(".tcx"))
        {
            return file;
        }
        return new File(file.getPath()+"."+extension);
    }
}
