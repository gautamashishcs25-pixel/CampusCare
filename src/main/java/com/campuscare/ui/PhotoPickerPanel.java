package com.campuscare.ui;

import com.campuscare.service.PhotoService;
import com.campuscare.service.ServiceException;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Reusable Swing component allowing users to select up to 3 JPG/JPEG/PNG photographs
 * (max 5 MB each), inspect thumbnail previews, and remove selected files before submission.
 */
public final class PhotoPickerPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final int THUMB_SIZE = 72;

    private final transient PhotoService photoService;
    private final transient List<File> selectedFiles = new ArrayList<>();
    private final JPanel previewStrip = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
    private final JLabel countLabel = new JLabel("0 / 3 photos selected (JPG, JPEG, PNG; max 5 MB each)");

    /**
     * Constructs a {@code PhotoPickerPanel} backed by the given {@link PhotoService}.
     *
     * @param photoService photo validation service
     */
    public PhotoPickerPanel(PhotoService photoService) {
        this.photoService = Objects.requireNonNull(photoService, "PhotoService must not be null");
        setLayout(new BorderLayout(0, 6));
        setOpaque(false);

        JButton addButton = new JButton("Attach Photo...");
        UITheme.styleSecondaryButton(addButton);
        addButton.addActionListener(e -> choosePhotos());

        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        topBar.setOpaque(false);
        topBar.add(addButton);
        countLabel.setFont(UITheme.SMALL_FONT);
        countLabel.setForeground(UITheme.TEXT_MUTED);
        topBar.add(countLabel);

        previewStrip.setOpaque(false);
        add(topBar, BorderLayout.NORTH);
        add(previewStrip, BorderLayout.CENTER);
    }

    /**
     * Returns an immutable copy of currently selected validated image files.
     */
    public List<File> getSelectedFiles() {
        return List.copyOf(selectedFiles);
    }

    /**
     * Clears all selected photographs and previews.
     */
    public void clear() {
        selectedFiles.clear();
        refreshPreviews();
    }

    private void choosePhotos() {
        if (selectedFiles.size() >= PhotoService.MAX_PHOTOS_PER_SUBMISSION) {
            UITheme.showError(
                    this,
                    "You can attach at most " + PhotoService.MAX_PHOTOS_PER_SUBMISSION + " photographs.");
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setMultiSelectionEnabled(true);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter("Image Files (JPG, JPEG, PNG)", "jpg", "jpeg", "png"));

        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File[] files = chooser.getSelectedFiles();
        if (files == null || files.length == 0) {
            File single = chooser.getSelectedFile();
            if (single != null) {
                files = new File[]{single};
            }
        }
        if (files == null) {
            return;
        }

        for (File file : files) {
            if (selectedFiles.size() >= PhotoService.MAX_PHOTOS_PER_SUBMISSION) {
                UITheme.showError(
                        this,
                        "Maximum of " + PhotoService.MAX_PHOTOS_PER_SUBMISSION
                                + " photographs reached. Extra files were skipped.");
                break;
            }
            if (selectedFiles.contains(file)) {
                continue;
            }
            try {
                photoService.validateFile(file);
                selectedFiles.add(file);
            } catch (ServiceException ex) {
                UITheme.showError(this, ex.getMessage());
            }
        }
        refreshPreviews();
    }

    private void refreshPreviews() {
        previewStrip.removeAll();
        for (int i = 0; i < selectedFiles.size(); i++) {
            final int index = i;
            File file = selectedFiles.get(i);
            JPanel card = new JPanel();
            card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
            card.setBackground(UITheme.BACKGROUND);
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(UITheme.BORDER_COLOR, 1),
                    BorderFactory.createEmptyBorder(4, 6, 4, 6)));

            JLabel thumbLabel = createThumbnailLabel(file);
            thumbLabel.setAlignmentX(CENTER_ALIGNMENT);

            String shortName = file.getName().length() > 14
                    ? file.getName().substring(0, 11) + "..."
                    : file.getName();
            JLabel nameLabel = new JLabel(shortName, SwingConstants.CENTER);
            nameLabel.setFont(UITheme.SMALL_FONT);
            nameLabel.setAlignmentX(CENTER_ALIGNMENT);

            JButton removeButton = new JButton("Remove");
            UITheme.styleSecondaryButton(removeButton);
            removeButton.setFont(UITheme.SMALL_FONT);
            removeButton.setAlignmentX(CENTER_ALIGNMENT);
            removeButton.addActionListener(e -> {
                selectedFiles.remove(index);
                refreshPreviews();
            });

            card.add(thumbLabel);
            card.add(Box.createVerticalStrut(4));
            card.add(nameLabel);
            card.add(Box.createVerticalStrut(4));
            card.add(removeButton);
            previewStrip.add(card);
        }

        countLabel.setText(
                selectedFiles.size() + " / " + PhotoService.MAX_PHOTOS_PER_SUBMISSION
                        + " photos selected (JPG, JPEG, PNG; max 5 MB each)");
        previewStrip.revalidate();
        previewStrip.repaint();
    }

    private JLabel createThumbnailLabel(File file) {
        JLabel label = new JLabel();
        label.setPreferredSize(new Dimension(THUMB_SIZE, THUMB_SIZE));
        label.setHorizontalAlignment(SwingConstants.CENTER);
        try {
            BufferedImage img = ImageIO.read(file);
            if (img != null) {
                Image scaled = scaleProportionally(img, THUMB_SIZE, THUMB_SIZE);
                label.setIcon(new ImageIcon(scaled));
                return label;
            }
        } catch (IOException ignored) {
            // Handled by placeholder text.
        }
        label.setText("[Preview]");
        return label;
    }

    static Image scaleProportionally(BufferedImage source, int maxW, int maxH) {
        double scale = Math.min((double) maxW / source.getWidth(), (double) maxH / source.getHeight());
        scale = Math.min(scale, 1.0);
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        return source.getScaledInstance(width, height, Image.SCALE_SMOOTH);
    }
}
