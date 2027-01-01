package View;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.Path2D;

/** A small speaker button opens the settings without moving the game controls. */
final class EffectControls extends JButton {
    private final EffectSettings settings;
    private final Runnable onChange;

    EffectControls(EffectSettings settings, Runnable onChange) {
        this.settings = settings;
        this.onChange = onChange;
        setPreferredSize(new Dimension(34, 34));
        setContentAreaFilled(false);
        setFocusPainted(true);
        setBorderPainted(false);
        setToolTipText("Sound and animation settings");
        getAccessibleContext().setAccessibleName(getToolTipText());
        addActionListener(event -> openSettings());
    }

    private void openSettings() {
        EffectSettings.Values values = settings.get();
        JPopupMenu menu = new JPopupMenu();
        JPanel entries = new JPanel();
        entries.setBorder(new EmptyBorder(8, 12, 8, 12));
        entries.setLayout(new BoxLayout(entries, BoxLayout.Y_AXIS));
        JCheckBox mute = new JCheckBox("Mute all sound", values.muted());
        JCheckBox effects = new JCheckBox("Sound effects", values.effects());
        JCheckBox music = new JCheckBox("Background music", values.music());
        JCheckBox reduced = new JCheckBox("Reduced motion", values.reducedMotion());
        JCheckBox preview = new JCheckBox("Movement preview", values.preview());
        JSlider effectsVolume = slider(entries, "Sound effects volume", 0, 100, values.effectsVolume());
        JSlider musicVolume = slider(entries, "Music volume", 0, 100, values.musicVolume());
        JSlider speed = slider(entries, "Animation speed", 50, 200, values.speed());
        for (JCheckBox check : new JCheckBox[]{mute, effects, music, reduced, preview}) {
            check.setAlignmentX(LEFT_ALIGNMENT);
            entries.add(check);
        }
        Runnable update = () -> {
            settings.set(new EffectSettings.Values(mute.isSelected(), effects.isSelected(), music.isSelected(),
                    effectsVolume.getValue(), musicVolume.getValue(), speed.getValue(),
                    reduced.isSelected(), preview.isSelected()));
            onChange.run();
            repaint();
        };
        for (JCheckBox check : new JCheckBox[]{mute, effects, music, reduced, preview}) {
            check.addActionListener(event -> update.run());
        }
        for (JSlider control : new JSlider[]{effectsVolume, musicVolume, speed}) {
            control.addChangeListener(event -> {
                if (!control.getValueIsAdjusting()) update.run();
            });
        }
        menu.add(entries);
        menu.show(this, 0, getHeight());
    }

    private static JSlider slider(JPanel entries, String name, int minimum, int maximum, int value) {
        JLabel label = new JLabel(name + " " + value + "%");
        JSlider slider = new JSlider(minimum, maximum, value);
        slider.getAccessibleContext().setAccessibleName(name);
        label.setLabelFor(slider);
        slider.addChangeListener(event -> label.setText(name + " " + slider.getValue() + "%"));
        slider.setAlignmentX(LEFT_ALIGNMENT);
        label.setAlignmentX(LEFT_ALIGNMENT);
        entries.add(label);
        entries.add(slider);
        return slider;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(75, 32, 95));
        g.fillRoundRect(2, 2, getWidth() - 4, getHeight() - 4, 11, 11);
        g.setColor(BoardEffects.GOLD);
        g.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 11, 11);
        Path2D speaker = new Path2D.Double();
        speaker.moveTo(8, 14);
        speaker.lineTo(12, 14);
        speaker.lineTo(17, 10);
        speaker.lineTo(17, 24);
        speaker.lineTo(12, 20);
        speaker.lineTo(8, 20);
        speaker.closePath();
        g.fill(speaker);
        g.setStroke(new BasicStroke(1.5f));
        if (settings.get().muted()) {
            g.drawLine(20, 14, 26, 20);
            g.drawLine(26, 14, 20, 20);
        } else {
            g.drawArc(17, 11, 9, 12, -62, 124);
            g.drawArc(17, 8, 14, 18, -62, 124);
        }
        g.dispose();
    }
}
