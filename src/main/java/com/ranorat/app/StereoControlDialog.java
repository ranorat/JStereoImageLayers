package com.ranorat.app;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

public class StereoControlDialog extends JDialog {
    private final JFrame parentFrame;
    private final List<StereoLayer> layers;
    private final Runnable onRepaintRequested;
    private final JPanel scrollContainer;
    
    // 履歴マネージャーのインスタンス保持
    private final StereoHistoryManager historyManager = new StereoHistoryManager();

    private JButton globalUndoBtn; 
    private JButton globalRedoBtn; 
    private static File lastCurrentDirectory = null;

    public StereoControlDialog(JFrame parent, List<StereoLayer> layers, Runnable onRepaintRequested) {
        super(parent, "コントロールパネル (調整・順序・出力)", false);
        this.parentFrame = parent;
        this.layers = layers;
        this.onRepaintRequested = onRepaintRequested;

        setSize(850, 880); 
        setLocation(1260, 50);
        setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        JPanel mainPanel = new JPanel(new BorderLayout());

        // --- 上部グローバルボタン・ツールバー ---
        JPanel topGlobalPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        topGlobalPanel.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Color.LIGHT_GRAY));

        JButton globalSwapBtn = new JButton("【一括】左右を入れ替える");
        globalSwapBtn.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        globalSwapBtn.addActionListener(e -> {
            historyManager.pushState(layers);
            for (StereoLayer layer : layers) {
                BufferedImage tmp = layer.getLeftImg();
                layer.setLeftImg(layer.getRightImg());
                layer.setRightImg(tmp);
                layer.setParallax(-layer.getParallax()); 
            }
            onRepaintRequested.run();
            refreshControlPanel();
            updateButtonStates();
        });
        topGlobalPanel.add(globalSwapBtn);

        JButton globalResetBtn = new JButton("【一括】すべて数値を0へ");
        globalResetBtn.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        globalResetBtn.setBackground(new Color(180, 50, 50));
        globalResetBtn.setForeground(Color.WHITE);
        globalResetBtn.addActionListener(e -> {
            historyManager.pushState(layers);
            for (StereoLayer layer : layers) {
                layer.setParallax(0);
                layer.setOffsetX(0);
                layer.setOffsetY(0);
                layer.setVisible(true);
            }
            onRepaintRequested.run();
            refreshControlPanel();
            updateButtonStates();
        });
        topGlobalPanel.add(globalResetBtn);

        globalUndoBtn = new JButton("Undo [0]");
        globalUndoBtn.setEnabled(false);
        globalUndoBtn.addActionListener(e -> {
            historyManager.undo(layers, () -> {
                // 重要: モデルが復元された直後に UI を完全にリフレッシュ
                refreshControlPanel();
                onRepaintRequested.run();
                updateButtonStates();
            });
        });
        topGlobalPanel.add(globalUndoBtn);

        globalRedoBtn = new JButton("Redo [0]");
        globalRedoBtn.setEnabled(false);
        globalRedoBtn.addActionListener(e -> {
            historyManager.redo(layers, () -> {
                refreshControlPanel();
                onRepaintRequested.run();
                updateButtonStates();
            });
        });
        topGlobalPanel.add(globalRedoBtn);

        mainPanel.add(topGlobalPanel, BorderLayout.NORTH);

        scrollContainer = new JPanel();
        scrollContainer.setLayout(new BoxLayout(scrollContainer, BoxLayout.Y_AXIS));
        scrollContainer.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        refreshControlPanel();

        JScrollPane scrollPane = new JScrollPane(scrollContainer);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        mainPanel.add(scrollPane, BorderLayout.CENTER);

        JPanel exportPanel = new JPanel(new BorderLayout());
        exportPanel.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Color.LIGHT_GRAY));
        
        JLabel versionLabel = new JLabel("  JStereoImageLayers " + StereoAdjusterGUI.VERSION);
        versionLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        versionLabel.setForeground(Color.GRAY);
        exportPanel.add(versionLabel, BorderLayout.WEST);

        JButton exportBtn = new JButton("編集後の画像を出力 (3ファイル一括保存)");
        exportBtn.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        exportBtn.setBackground(new Color(40, 120, 40));
        exportBtn.setForeground(Color.WHITE);
        exportBtn.addActionListener(e -> exportCombinedImages());
        
        JPanel btnWrapper = new JPanel(new FlowLayout(FlowLayout.RIGHT, 15, 10));
        btnWrapper.add(exportBtn);
        exportPanel.add(btnWrapper, BorderLayout.EAST);

        mainPanel.add(exportPanel, BorderLayout.SOUTH);

        add(mainPanel);
    }

public void saveToUndoStack() {
        historyManager.pushState(layers);
        updateButtonStates();
    }

    private void updateButtonStates() {
        if (globalUndoBtn != null) {
            globalUndoBtn.setText("Undo [" + historyManager.getUndoSize() + "]");
            globalUndoBtn.setEnabled(historyManager.canUndo());
        }
        if (globalRedoBtn != null) {
            globalRedoBtn.setText("Redo [" + historyManager.getRedoSize() + "]");
            globalRedoBtn.setEnabled(historyManager.canRedo());
        }
    }

public void refreshControlPanel() {
        scrollContainer.removeAll();

        int absoluteMaxImgW = 480; 
        int absoluteMaxImgH = 480;
        for (StereoLayer layer : layers) {
            if (layer.getLeftImg() != null) {
                absoluteMaxImgW = Math.max(absoluteMaxImgW, layer.getLeftImg().getWidth());
                absoluteMaxImgH = Math.max(absoluteMaxImgH, layer.getLeftImg().getHeight());
            }
            if (layer.getRightImg() != null) {
                absoluteMaxImgW = Math.max(absoluteMaxImgW, layer.getRightImg().getWidth());
                absoluteMaxImgH = Math.max(absoluteMaxImgH, layer.getRightImg().getHeight());
            }
        }

        int globalMaxLimit = absoluteMaxImgW / 2; 
        int globalMinLimit = -globalMaxLimit;

        int offsetMaxX = absoluteMaxImgW / 2;
        int offsetMinX = -offsetMaxX;
        int offsetMaxY = absoluteMaxImgH / 2;
        int offsetMinY = -offsetMaxY;

        // 小さい目盛り数字用のフォント
        Font tickFont = new Font(Font.SANS_SERIF, Font.PLAIN, 9);
        Font titleFont = new Font(Font.SANS_SERIF, Font.PLAIN, 10);

        for (int i = 0; i < layers.size(); i++) {
            final int index = i;
            StereoLayer layer = layers.get(i);

            if (layer.getParallax() > globalMaxLimit) layer.setParallax(globalMaxLimit);
            if (layer.getParallax() < globalMinLimit) layer.setParallax(globalMinLimit);
            if (layer.getOffsetX() > offsetMaxX) layer.setOffsetX(offsetMaxX);
            if (layer.getOffsetX() < offsetMinX) layer.setOffsetX(offsetMinX);
            if (layer.getOffsetY() > offsetMaxY) layer.setOffsetY(offsetMaxY);
            if (layer.getOffsetY() < offsetMinY) layer.setOffsetY(offsetMinY);

            JPanel setPanel = new JPanel(new GridBagLayout());
            setPanel.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEtchedBorder(),
                "【レイヤー順 " + (i + 1) + "】 元のセット番号: " + (layer.getOriginalId() + 1),
                javax.swing.border.TitledBorder.LEFT,
                javax.swing.border.TitledBorder.TOP,
                new Font(Font.SANS_SERIF, Font.BOLD, 11)
            ));

            GridBagConstraints gbc = new GridBagConstraints();
            gbc.fill = GridBagConstraints.BOTH;
            gbc.insets = new Insets(1, 4, 1, 4); // 上下余白を大幅カット

            // 1. 左側パネル（ミニプレビュー ＋ 下部に「表示」チェックボックス）
            gbc.gridx = 0; gbc.gridy = 0;
            gbc.gridheight = 2; gbc.weightx = 0.0; gbc.weighty = 0.0;

            JPanel leftPanel = new JPanel();
            leftPanel.setLayout(new BoxLayout(leftPanel, BoxLayout.Y_AXIS));

            JPanel previewPanel = new JPanel() {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    if (layer.getLeftImg() != null) g.drawImage(layer.getLeftImg(), 4, 4, 42, 32, null);
                    if (layer.getRightImg() != null) g.drawImage(layer.getRightImg(), 50, 4, 42, 32, null);
                    g.setColor(Color.DARK_GRAY);
                    g.drawRect(4, 4, 42, 32); g.drawRect(50, 4, 42, 32);
                    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 9));
                    g.drawString("L", 21, 46); g.drawString("R", 67, 46);
                }
            };
            previewPanel.setPreferredSize(new Dimension(98, 50));
            previewPanel.setMaximumSize(new Dimension(98, 50));
            previewPanel.setBorder(BorderFactory.createLineBorder(Color.LIGHT_GRAY));
            previewPanel.setAlignmentX(Component.CENTER_ALIGNMENT);

            JCheckBox visibleCheck = new JCheckBox("表示", layer.isVisible());
            visibleCheck.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
            visibleCheck.setFocusable(false);
            visibleCheck.setAlignmentX(Component.CENTER_ALIGNMENT);
            visibleCheck.addActionListener(e -> {
                saveToUndoStack();
                layer.setVisible(visibleCheck.isSelected());
                onRepaintRequested.run();
            });

            leftPanel.add(previewPanel);
            leftPanel.add(Box.createVerticalStrut(2));
            leftPanel.add(visibleCheck);

            setPanel.add(leftPanel, gbc);

            // 2. 視差調整スライダー（中央上段）
            gbc.gridx = 1; gbc.gridy = 0;
            gbc.gridheight = 1; gbc.weightx = 1.0; gbc.weighty = 0.0;
            JPanel parallaxContainer = new JPanel(new BorderLayout(5, 0));
            parallaxContainer.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEmptyBorder(), "視差調整",
                javax.swing.border.TitledBorder.LEFT, javax.swing.border.TitledBorder.TOP, titleFont
            ));

            JSlider parallaxSlider = new JSlider(globalMinLimit, globalMaxLimit, layer.getParallax());
            parallaxSlider.setFocusable(true);
            
            JTextField pField = new JTextField(String.valueOf(layer.getParallax()), 4);
            pField.setHorizontalAlignment(JTextField.RIGHT);

            java.util.Hashtable<Integer, JLabel> labelTableP = new java.util.Hashtable<>();
            labelTableP.put(globalMinLimit, createSmallLabel(globalMinLimit, tickFont));
            labelTableP.put(0, createSmallLabel(0, tickFont));
            labelTableP.put(globalMaxLimit, createSmallLabel(globalMaxLimit, tickFont));
            parallaxSlider.setLabelTable(labelTableP);
            parallaxSlider.setMajorTickSpacing(globalMaxLimit);
            parallaxSlider.setPaintTicks(true);
            parallaxSlider.setPaintLabels(true);

            parallaxSlider.addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { saveToUndoStack(); }
            });
            parallaxSlider.addChangeListener(e -> {
                int val = parallaxSlider.getValue();
                layer.setParallax(val);
                pField.setText(String.valueOf(val));
                onRepaintRequested.run();
            });

            Action applyPText = new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    try {
                        int val = Integer.parseInt(pField.getText().trim());
                        val = Math.max(globalMinLimit, Math.min(globalMaxLimit, val));
                        saveToUndoStack();
                        layer.setParallax(val);
                        parallaxSlider.setValue(val);
                        pField.setText(String.valueOf(val));
                        onRepaintRequested.run();
                    } catch (NumberFormatException ex) {
                        pField.setText(String.valueOf(layer.getParallax()));
                    }
                }
            };
            pField.addActionListener(applyPText);
            pField.addFocusListener(new java.awt.event.FocusAdapter() {
                @Override public void focusLost(java.awt.event.FocusEvent e) { applyPText.actionPerformed(null); }
            });

            parallaxContainer.add(parallaxSlider, BorderLayout.CENTER);
            parallaxContainer.add(pField, BorderLayout.EAST);
            setPanel.add(parallaxContainer, gbc);

            // 3. 位置移動スライダー（中央下段）
            gbc.gridx = 1; gbc.gridy = 1;
            gbc.gridheight = 1; gbc.weightx = 1.0; gbc.weighty = 0.0;
            JPanel moveContainer = new JPanel();
            moveContainer.setLayout(new BoxLayout(moveContainer, BoxLayout.Y_AXIS));
            moveContainer.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createEmptyBorder(), "位置移動 (X / Y)",
                javax.swing.border.TitledBorder.LEFT, javax.swing.border.TitledBorder.TOP, titleFont
            ));

            // --- X軸 ---
            JPanel xPanel = new JPanel(new BorderLayout(5, 0));
            JLabel xLabel = new JLabel(" X: ");
            xLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));

            JSlider xSlider = new JSlider(offsetMinX, offsetMaxX, layer.getOffsetX());
            xSlider.setFocusable(true);

            java.util.Hashtable<Integer, JLabel> labelTableX = new java.util.Hashtable<>();
            labelTableX.put(offsetMinX, createSmallLabel(offsetMinX, tickFont));
            labelTableX.put(0, createSmallLabel(0, tickFont));
            labelTableX.put(offsetMaxX, createSmallLabel(offsetMaxX, tickFont));
            xSlider.setLabelTable(labelTableX);
            xSlider.setMajorTickSpacing(offsetMaxX);
            xSlider.setPaintTicks(true);
            xSlider.setPaintLabels(true);

            JTextField xField = new JTextField(String.valueOf(layer.getOffsetX()), 4);
            xField.setHorizontalAlignment(JTextField.RIGHT);

            xSlider.addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { saveToUndoStack(); }
            });
            xSlider.addChangeListener(e -> {
                int val = xSlider.getValue();
                layer.setOffsetX(val);
                xField.setText(String.valueOf(val));
                onRepaintRequested.run();
            });

            Action applyXText = new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    try {
                        int val = Integer.parseInt(xField.getText().trim());
                        val = Math.max(offsetMinX, Math.min(offsetMaxX, val));
                        saveToUndoStack();
                        layer.setOffsetX(val);
                        xSlider.setValue(val);
                        xField.setText(String.valueOf(val));
                        onRepaintRequested.run();
                    } catch (NumberFormatException ex) {
                        xField.setText(String.valueOf(layer.getOffsetX()));
                    }
                }
            };
            xField.addActionListener(applyXText);
            xField.addFocusListener(new java.awt.event.FocusAdapter() {
                @Override public void focusLost(java.awt.event.FocusEvent e) { applyXText.actionPerformed(null); }
            });

            xPanel.add(xLabel, BorderLayout.WEST);
            xPanel.add(xSlider, BorderLayout.CENTER);
            xPanel.add(xField, BorderLayout.EAST);

            // --- Y軸 ---
            JPanel yPanel = new JPanel(new BorderLayout(5, 0));
            JLabel yLabel = new JLabel(" Y: ");
            yLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));

            JSlider ySlider = new JSlider(offsetMinY, offsetMaxY, layer.getOffsetY());
            ySlider.setFocusable(true);

            java.util.Hashtable<Integer, JLabel> labelTableY = new java.util.Hashtable<>();
            labelTableY.put(offsetMinY, createSmallLabel(offsetMinY, tickFont));
            labelTableY.put(0, createSmallLabel(0, tickFont));
            labelTableY.put(offsetMaxY, createSmallLabel(offsetMaxY, tickFont));
            ySlider.setLabelTable(labelTableY);
            ySlider.setMajorTickSpacing(offsetMaxY);
            ySlider.setPaintTicks(true);
            ySlider.setPaintLabels(true);

            JTextField yField = new JTextField(String.valueOf(layer.getOffsetY()), 4);
            yField.setHorizontalAlignment(JTextField.RIGHT);

            ySlider.addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { saveToUndoStack(); }
            });
            ySlider.addChangeListener(e -> {
                int val = ySlider.getValue();
                layer.setOffsetY(val);
                yField.setText(String.valueOf(val));
                onRepaintRequested.run();
            });

            Action applyYText = new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    try {
                        int val = Integer.parseInt(yField.getText().trim());
                        val = Math.max(offsetMinY, Math.min(offsetMaxY, val));
                        saveToUndoStack();
                        layer.setOffsetY(val);
                        ySlider.setValue(val);
                        yField.setText(String.valueOf(val));
                        onRepaintRequested.run();
                    } catch (NumberFormatException ex) {
                        yField.setText(String.valueOf(layer.getOffsetY()));
                    }
                }
            };
            yField.addActionListener(applyYText);
            yField.addFocusListener(new java.awt.event.FocusAdapter() {
                @Override public void focusLost(java.awt.event.FocusEvent e) { applyYText.actionPerformed(null); }
            });

            yPanel.add(yLabel, BorderLayout.WEST);
            yPanel.add(ySlider, BorderLayout.CENTER);
            yPanel.add(yField, BorderLayout.EAST);

            moveContainer.add(xPanel);
            moveContainer.add(Box.createVerticalStrut(1));
            moveContainer.add(yPanel);
            setPanel.add(moveContainer, gbc);

            // 4. システムボタン群（右側：きれいな2x2格子配置）
            gbc.gridx = 2; gbc.gridy = 0;
            gbc.gridheight = 2; gbc.weightx = 0.0; gbc.weighty = 0.0;
            JPanel systemBtnPanel = new JPanel(new GridLayout(2, 2, 3, 3));

            JButton upBtn = new JButton("↑");
            upBtn.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            upBtn.setEnabled(index > 0);
            upBtn.addActionListener(e -> {
                saveToUndoStack();
                StereoLayer target = layers.remove(index);
                layers.add(index - 1, target);
                refreshControlPanel(); 
                onRepaintRequested.run();
            });

            JButton downBtn = new JButton("↓");
            downBtn.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            downBtn.setEnabled(index < layers.size() - 1);
            downBtn.addActionListener(e -> {
                saveToUndoStack();
                StereoLayer target = layers.remove(index);
                layers.add(index + 1, target);
                refreshControlPanel(); 
                onRepaintRequested.run();
            });

            JButton swapBtn = new JButton("左右入替");
            swapBtn.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            swapBtn.addActionListener(e -> {
                saveToUndoStack();
                BufferedImage tmp = layer.getLeftImg();
                layer.setLeftImg(layer.getRightImg());
                layer.setRightImg(tmp);
                layer.setParallax(-layer.getParallax());
                onRepaintRequested.run();
                previewPanel.repaint();
            });

            JButton localResetBtn = new JButton("クリア");
            localResetBtn.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            localResetBtn.setBackground(new Color(230, 230, 230));
            localResetBtn.addActionListener(e -> {
                saveToUndoStack();
                layer.setParallax(0);
                layer.setOffsetX(0);
                layer.setOffsetY(0);
                layer.setVisible(true);

                // 改修: ここで初期状態へリセット
                layer.resetToInitial();

                onRepaintRequested.run();
                refreshControlPanel();
            });

            systemBtnPanel.add(upBtn);
            systemBtnPanel.add(swapBtn);
            systemBtnPanel.add(downBtn);
            systemBtnPanel.add(localResetBtn);

            setPanel.add(systemBtnPanel, gbc);

            StereoDragAndDropHandler.attach(setPanel, layer, parentFrame, () -> {
                saveToUndoStack();
                onRepaintRequested.run();
                refreshControlPanel(); 
            });

            scrollContainer.add(setPanel);
            scrollContainer.add(Box.createVerticalStrut(4));
        }

        scrollContainer.revalidate();
        scrollContainer.repaint();
    }

    // 小さいラベル文字を作成するヘルパーメソッド（StereoControlDialog クラス内に追加）
    private JLabel createSmallLabel(int value, Font font) {
        JLabel label = new JLabel(String.valueOf(value));
        label.setFont(font);
        return label;
    }

    private void exportCombinedImages() {
        int maxW = 1, maxH = 1;
        for (StereoLayer layer : layers) {
            if (!layer.isVisible()) continue; // 非表示レイヤーは出力対象から除外
            if (layer.getLeftImg() != null) { maxW = Math.max(maxW, layer.getLeftImg().getWidth()); maxH = Math.max(maxH, layer.getLeftImg().getHeight()); }
            if (layer.getRightImg() != null) { maxW = Math.max(maxW, layer.getRightImg().getWidth()); maxH = Math.max(maxH, layer.getRightImg().getHeight()); }
        }

        int cx = maxW / 2;
        int cy = maxH / 2;

        int minWorkX = 0, maxWorkX = maxW;
        int minWorkY = 0, maxWorkY = maxH;

        for (StereoLayer layer : layers) {
            if (!layer.isVisible()) continue;
            if (layer.getLeftImg() != null) {
                int iw = layer.getLeftImg().getWidth(), ih = layer.getLeftImg().getHeight();
                minWorkX = Math.min(minWorkX, cx - (iw / 2) + layer.getOffsetX());
                maxWorkX = Math.max(maxWorkX, cx - (iw / 2) + layer.getOffsetX() + iw);
                minWorkY = Math.min(minWorkY, cy - (ih / 2) + layer.getOffsetY());
                maxWorkY = Math.max(maxWorkY, cy - (ih / 2) + layer.getOffsetY() + ih);
            }
            if (layer.getRightImg() != null) {
                int iw = layer.getRightImg().getWidth(), ih = layer.getRightImg().getHeight();
                minWorkX = Math.min(minWorkX, cx - (iw / 2) + layer.getParallax() + layer.getOffsetX());
                maxWorkX = Math.max(maxWorkX, cx - (iw / 2) + layer.getParallax() + layer.getOffsetX() + iw);
                minWorkY = Math.min(minWorkY, cy - (ih / 2) + layer.getOffsetY());
                maxWorkY = Math.max(maxWorkY, cy - (ih / 2) + layer.getOffsetY() + ih);
            }
        }

        int workW = maxWorkX - minWorkX;
        int workH = maxWorkY - minWorkY;

        BufferedImage finalLeft = new BufferedImage(workW, workH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gL = finalLeft.createGraphics();
        for (int i = layers.size() - 1; i >= 0; i--) {
            StereoLayer layer = layers.get(i);
            if (!layer.isVisible()) continue;
            if (layer.getLeftImg() != null) {
                gL.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1.0f));
                int iw = layer.getLeftImg().getWidth(), ih = layer.getLeftImg().getHeight();
                gL.drawImage(layer.getLeftImg(), cx - (iw / 2) + layer.getOffsetX() - minWorkX, cy - (ih / 2) + layer.getOffsetY() - minWorkY, null);
            }
        }
        gL.dispose();

        BufferedImage finalRight = new BufferedImage(workW, workH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gR = finalRight.createGraphics();
        for (int i = layers.size() - 1; i >= 0; i--) {
            StereoLayer layer = layers.get(i);
            if (!layer.isVisible()) continue;
            if (layer.getRightImg() != null) {
                gR.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1.0f));
                int iw = layer.getRightImg().getWidth(), ih = layer.getRightImg().getHeight();
                gR.drawImage(layer.getRightImg(), cx - (iw / 2) + layer.getParallax() + layer.getOffsetX() - minWorkX, cy - (ih / 2) + layer.getOffsetY() - minWorkY, null);
            }
        }
        gR.dispose();

        String[] options = {"補助点あり (With Dots)", "補助点なし (No Dots)"};
        int dotChoice = JOptionPane.showOptionDialog(this, "左右結合画像に立体視用の補助点を含めますか？", 
                "補助点の選択", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options);
        if (dotChoice == JOptionPane.CLOSED_OPTION) return;

        int padTop = (dotChoice == 0) ? 24 : 0;
        BufferedImage combined = new BufferedImage(workW * 2, workH + padTop, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gC = combined.createGraphics();
        
        gC.setColor(new Color(25, 25, 25)); 
        gC.fillRect(0, 0, combined.getWidth(), combined.getHeight());
        gC.drawImage(finalLeft, 0, padTop, null);
        gC.drawImage(finalRight, workW, padTop, null);

        if (dotChoice == 0) {
            gC.setColor(new Color(200, 200, 200));
            gC.fillRect(0, 0, combined.getWidth(), padTop);

            int dlX = workW / 2;
            int drX = workW + workW / 2;
            int dY = padTop / 2;

            drawStereoDot(gC, dlX, dY);
            drawStereoDot(gC, drX, dY);
        }
        gC.dispose();

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("保存先フォルダを選択してファイル名を入力してください");
        if (lastCurrentDirectory != null) {
            chooser.setCurrentDirectory(lastCurrentDirectory);
        }

        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("_yyyyMMdd_HHmmss");
        String timestamp = sdf.format(new java.util.Date());
        chooser.setSelectedFile(new File("stereo_result" + timestamp + ".png"));

        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            lastCurrentDirectory = chooser.getCurrentDirectory();
            File baseFile = chooser.getSelectedFile();
            String path = baseFile.getAbsolutePath();
            if (path.toLowerCase().endsWith(".png")) path = path.substring(0, path.length() - 4);
            try {
                ImageIO.write(finalLeft, "PNG", new File(path + "_left.png"));
                ImageIO.write(finalRight, "PNG", new File(path + "_right.png"));
                ImageIO.write(combined, "PNG", new File(path + "_combined.png"));
                JOptionPane.showMessageDialog(this, "画像を保存しました！");
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        }
    }

    private void drawStereoDot(Graphics2D g2d, int cx, int cy) {
        g2d.setColor(Color.BLACK); g2d.fillOval(cx - 6, cy - 6, 12, 12);
        g2d.setColor(Color.WHITE); g2d.fillOval(cx - 3, cy - 3, 6, 6);
    }
}
