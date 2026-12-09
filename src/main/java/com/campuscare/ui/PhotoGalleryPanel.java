package com.campuscare.ui;

import com.campuscare.model.ItemPhoto;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;

/**
 * Reusable Swing gallery displaying persistent photographs retrieved from MySQL
 * with click-to-enlarge modal viewing.
 */
public final class PhotoGalleryPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final int THUMB_SIZE = 96;

    /**
     * Constructs an empty gallery panel.
     */
    public PhotoGalleryPanel() {
        setLayout(new FlowLayout(FlowLayout.LEFT, 10, 8));
        setBackground(UITheme.SURFACE);
        setPhotos(List.of());
    }

    /**
     * Populates the gallery with the given persisted photographs.
     *
     * @param photos list of {@link ItemPhoto} records
     */
    public void setPhotos(List<ItemPhoto> photos) {
        removeAll();
        if (photos == null || photos.isEmpty()) {
            JLabel emptyLabel = new JLabel("No photographs attached.");
            emptyLabel.setFont(UITheme.SMALL_FONT);
            emptyLabel.setForeground(UITheme.TEXT_MUTED);
            add(emptyLabel);
        } else {
            for (ItemPhoto photo : photos) {
                add(buildPhotoCard(photo));
            }
        }
        revalidate();
        repaint();
    }

    private JPanel buildPhotoCard(ItemPhoto photo) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(UITheme.BACKGROUND);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UITheme.BORDER_COLOR, 1),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));

        JLabel imgLabel = new JLabel();
        imgLabel.setPreferredSize(new Dimension(THUMB_SIZE, THUMB_SIZE));
        imgLabel.setHorizontalAlignment(SwingConstants.CENTER);
        imgLabel.setAlignmentX(CENTER_ALIGNMENT);

        BufferedImage decoded = decodeImage(photo.getPhotoData());
        if (decoded != null) {
            imgLabel.setIcon(new ImageIcon(PhotoPickerPanel.scaleProportionally(decoded, THUMB_SIZE, THUMB_SIZE)));
        } else {
            imgLabel.setText("[Unavailable]");
        }

        String originTag = photo.getSubmissionId() == null ? "Report Photo" : "Finder Evidence";
        JLabel tagLabel = new JLabel(originTag, SwingConstants.CENTER);
        tagLabel.setFont(UITheme.SMALL_FONT);
        tagLabel.setForeground(UITheme.PRIMARY);
        tagLabel.setAlignmentX(CENTER_ALIGNMENT);

        String shortName = photo.getFileName() != null && photo.getFileName().length() > 16
                ? photo.getFileName().substring(0, 13) + "..."
                : String.valueOf(photo.getFileName());
        JLabel nameLabel = new JLabel(shortName, SwingConstants.CENTER);
        nameLabel.setFont(UITheme.SMALL_FONT);
        nameLabel.setAlignmentX(CENTER_ALIGNMENT);

        JButton viewButton = new JButton("View");
        UITheme.styleSecondaryButton(viewButton);
        viewButton.setFont(UITheme.SMALL_FONT);
        viewButton.setAlignmentX(CENTER_ALIGNMENT);
        viewButton.addActionListener(e -> openFullPreview(photo, decoded));

        card.add(imgLabel);
        card.add(Box.createVerticalStrut(4));
        card.add(tagLabel);
        card.add(nameLabel);
        card.add(Box.createVerticalStrut(4));
        card.add(viewButton);
        return card;
    }

    private void openFullPreview(ItemPhoto photo, BufferedImage decoded) {
        if (decoded == null) {
            UITheme.showError(this, "Unable to decode image '" + photo.getFileName() + "'.");
            return;
        }
        Window owner = SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(owner, "Photo — " + photo.getFileName(), JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new BorderLayout());

        JLabel fullLabel = new JLabel(new ImageIcon(PhotoPickerPanel.scaleProportionally(decoded, 820, 600)));
        fullLabel.setHorizontalAlignment(SwingConstants.CENTER);
        fullLabel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JButton closeBtn = new JButton("Close");
        UITheme.styleSecondaryButton(closeBtn);
        closeBtn.addActionListener(e -> dialog.dispose());
        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        south.add(closeBtn);

        dialog.add(new JScrollPane(fullLabel), BorderLayout.CENTER);
        dialog.add(south, BorderLayout.SOUTH);
        dialog.setSize(new Dimension(760, 580));
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    private BufferedImage decodeImage(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes)) {
            return ImageIO.read(bais);
        } catch (IOException ex) {
            return null;
        }
    }
}
