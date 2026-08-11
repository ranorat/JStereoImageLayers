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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class StereoControlDialog extends JDialog {
    private final JFrame parentFrame;
    private final List<StereoLayer> layers;
    private final Runnable onRepaintRequested;
    private final JPanel scrollContainer;

    // 2回目以降のフォルダ表示ジャンプに利用するための記憶変数
    private static File lastCurrentDirectory = null;

    // マルチステップUndo履歴用の構造体とデックバッファ（最大20回分）
    private static class UndoState {
        int[] parallaxes;
        int[] offsetsX;
        int[] offsetsY;
    }
    private final Deque<UndoState> undoStack = new ArrayDeque<>();
    private JButton globalUndoBtn; 

    public StereoControlDialog(JFrame parent, List<StereoLayer> layers, Runnable onRepaintRequested) {
        super(parent, "コントロールパネル (調整・順序・出力)", false);
        this.parentFrame = parent;
        this.layers = layers;
        this.onRepaintRequested = onRepaintRequested;

        setSize(780, 880); 
        setLocation(1260, 50);
        setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        JPanel mainPanel = new JPanel(new BorderLayout());

        // 最上部：一括操作エリア
        JPanel topGlobalPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        topGlobalPanel.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Color.LIGHT_GRAY));

        // ?? 全体の左右一括入れ替えボタン
        JButton globalSwapBtn = new JButton("【一括】左右を入れ替える");
        globalSwapBtn.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        globalSwapBtn.addActionListener(e -> {
            saveToUndoStack(); 
            for (StereoLayer layer : layers) {
                BufferedImage tmp = layer.getLeftImg();
                layer.setLeftImg(layer.getRightImg());
                layer.setRightImg(tmp);
                layer.setParallax(-layer.getParallax()); 
            }
            onRepaintRequested.run();
            refreshControlPanel();
        });
        topGlobalPanel.add(globalSwapBtn);

        // ?? 一括リセットボタン
        JButton globalResetBtn = new JButton("【一括】すべてリセット (0に戻す)");
        globalResetBtn.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        globalResetBtn.setBackground(new Color(180, 50, 50));
        globalResetBtn.setForeground(Color.WHITE);
        globalResetBtn.addActionListener(e -> {
            undoStack.clear();
            if (globalUndoBtn != null) {
                globalUndoBtn.setText("元に戻す (Undo) [ 0 / 20 ]");
                globalUndoBtn.setEnabled(false);
            }
            for (StereoLayer layer : layers) {
                layer.setParallax(0);
                layer.setOffsetX(0);
                layer.setOffsetY(0);
            }
            onRepaintRequested.run();
            refreshControlPanel();
        });
        topGlobalPanel.add(globalResetBtn);

        // ?? Undoボタン
        globalUndoBtn = new JButton("元に戻す (Undo) [ 0 / 20 ]");
        globalUndoBtn.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        globalUndoBtn.setEnabled(false); 
        globalUndoBtn.addActionListener(e -> {
            if (!undoStack.isEmpty()) {
                UndoState state = undoStack.pop();
                for (int i = 0; i < layers.size(); i++) {
                    if (i < state.parallaxes.length) {
                        layers.get(i).setParallax(state.parallaxes[i]);
                        layers.get(i).setOffsetX(state.offsetsX[i]);
                        layers.get(i).setOffsetY(state.offsetsY[i]);
                    }
                }
                globalUndoBtn.setText("元に戻す (Undo) [ " + undoStack.size() + " / 20 ]");
                globalUndoBtn.setEnabled(!undoStack.isEmpty());
                onRepaintRequested.run();
                refreshControlPanel();
            }
        });
        topGlobalPanel.add(globalUndoBtn);

        mainPanel.add(topGlobalPanel, BorderLayout.NORTH);

        // 中央：各レイヤー設定スクロールコンテナ
        // 【修正】メソッド呼び出しよりも確実に前に new JPanel() を完了させます
        scrollContainer = new JPanel();
        scrollContainer.setLayout(new BoxLayout(scrollContainer, BoxLayout.Y_AXIS));
        scrollContainer.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // 【修正】scrollContainer が生成された直後に、中身を詰める命令を実行します
        refreshControlPanel();

        JScrollPane scrollPane = new JScrollPane(scrollContainer);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        mainPanel.add(scrollPane, BorderLayout.CENTER);

        // 最下部：エクスポート操作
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
        refreshControlPanel();
    }

    // 【修正後】状態を保存するたびに、Undoボタンのカウンタ数値をリアルタイム更新する
    public void saveToUndoStack() {
        UndoState state = new UndoState();
        state.parallaxes = new int[layers.size()];
        state.offsetsX = new int[layers.size()];
        state.offsetsY = new int[layers.size()];
        for (int i = 0; i < layers.size(); i++) {
            state.parallaxes[i] = layers.get(i).getParallax();
            state.offsetsX[i] = layers.get(i).getOffsetX();
            state.offsetsY[i] = layers.get(i).getOffsetY();
        }
        undoStack.push(state);
        if (undoStack.size() > 20) {
            undoStack.removeLast(); // 最大20履歴
        }
        if (globalUndoBtn != null) {
            // 【新規追加】スタックに積まれたタイミングでカウンタを更新
            globalUndoBtn.setText("元に戻す (Undo) [ " + undoStack.size() + " / 20 ]");
            globalUndoBtn.setEnabled(true);
        }
    }


//*************************************************

    // レイヤー一覧UIの動的構築 (上限値を「読み込まれている画像の中の最大幅の半分」に固定し、無限肥大バグを完全解決)
    public void refreshControlPanel() {
        scrollContainer.removeAll();

        // 画像のみの最大横幅を逆算（視差の無限肥大バグを完全に防ぐ核心）
        int absoluteMaxImgW = 480; 
        for (StereoLayer layer : layers) {
            if (layer.getLeftImg() != null) absoluteMaxImgW = Math.max(absoluteMaxImgW, layer.getLeftImg().getWidth());
            if (layer.getRightImg() != null) absoluteMaxImgW = Math.max(absoluteMaxImgW, layer.getRightImg().getWidth());
        }

        int globalMaxLimit = absoluteMaxImgW / 2; // 画像の半分を固定的上限にする
        int globalMinLimit = -globalMaxLimit;

        for (int i = 0; i < layers.size(); i++) {
            final int index = i;
            StereoLayer layer = layers.get(i);

            // 動的上限変化に伴う、はみ出し安全強制クランプ
            if (layer.getParallax() > globalMaxLimit) layer.setParallax(globalMaxLimit);
            if (layer.getParallax() < globalMinLimit) layer.setParallax(globalMinLimit);

            JPanel setPanel = new JPanel(new GridBagLayout());
            setPanel.setBorder(BorderFactory.createTitledBorder("【レイヤー順 " + (i + 1) + "】 元のセット番号: " + (layer.getOriginalId() + 1)));
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.fill = GridBagConstraints.HORIZONTAL;
            gbc.insets = new Insets(5, 8, 5, 8);

            // 1. ミニプレビュー
            gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.0; gbc.gridheight = 2;
            JPanel previewPanel = new JPanel() {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    if (layer.getLeftImg() != null) g.drawImage(layer.getLeftImg(), 5, 5, 45, 35, null);
                    if (layer.getRightImg() != null) g.drawImage(layer.getRightImg(), 55, 5, 45, 35, null);
                    g.setColor(Color.DARK_GRAY);
                    g.drawRect(5, 5, 45, 35); g.drawRect(55, 5, 45, 35);
                    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
                    g.drawString("L", 23, 52); g.drawString("R", 73, 52);
                }
            };
            previewPanel.setPreferredSize(new Dimension(105, 58));
            previewPanel.setBorder(BorderFactory.createLineBorder(Color.LIGHT_GRAY));
            setPanel.add(previewPanel, gbc);

            // 2. 視差スライダー ＆ 数値リアルタイム表示パネル
            gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 1.0; gbc.gridheight = 2;
            JPanel sliderContainer = new JPanel(new BorderLayout());
            
            JLabel parallaxValueLabel = new JLabel(" 視差: [ " + (layer.getParallax() >= 0 ? "+" : "") + layer.getParallax() + " px ]");
            parallaxValueLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
            
            JSlider parallaxSlider = new JSlider(globalMinLimit, globalMaxLimit, layer.getParallax());
            parallaxSlider.setLabelTable(null); 
            java.util.Hashtable<Integer, JLabel> labelTable = new java.util.Hashtable<>();
            labelTable.put(globalMinLimit, new JLabel(String.valueOf(globalMinLimit)));
            labelTable.put(0, new JLabel("0"));
            labelTable.put(globalMaxLimit, new JLabel(String.valueOf(globalMaxLimit)));
            
            parallaxSlider.setLabelTable(labelTable);
            parallaxSlider.setMajorTickSpacing(globalMaxLimit); 
            parallaxSlider.setPaintTicks(true);
            parallaxSlider.setPaintLabels(true);
            
            parallaxSlider.addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { saveToUndoStack(); }
            });
            
            parallaxSlider.addChangeListener(e -> {
                layer.setParallax(parallaxSlider.getValue());
                parallaxValueLabel.setText(" 視差: [ " + (layer.getParallax() >= 0 ? "+" : "") + layer.getParallax() + " px ]");
                onRepaintRequested.run();
            });
            sliderContainer.add(parallaxSlider, BorderLayout.CENTER);
            sliderContainer.add(parallaxValueLabel, BorderLayout.SOUTH);
            setPanel.add(sliderContainer, gbc);

            // 3. 移動キー ＆ システムボタン格納コンテナ
            gbc.gridx = 2; gbc.gridy = 0; gbc.weightx = 0.0; gbc.gridheight = 2;
            JPanel actionContainer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));

            JPanel moveWrapper = new JPanel();
            moveWrapper.setLayout(new BoxLayout(moveWrapper, BoxLayout.Y_AXIS));

            JLabel moveValueLabel = new JLabel("位置: (X: " + layer.getOffsetX() + ", Y: " + layer.getOffsetY() + ")");
            moveValueLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
            moveValueLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

            JPanel movePanel = new JPanel(new GridBagLayout());
            GridBagConstraints mGbc = new GridBagConstraints();
            mGbc.fill = GridBagConstraints.BOTH; mGbc.insets = new Insets(1, 1, 1, 1);


//******************************************

            JButton moveUp = new JButton("") {
                @Override protected void paintComponent(Graphics g) {
                    super.paintComponent(g); Graphics2D g2d = (Graphics2D) g;
                    g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2d.setColor(isEnabled() ? Color.BLACK : Color.GRAY);
                    int[] x = {getWidth()/2, getWidth()/2 - 5, getWidth()/2 + 5};
                    int[] y = {getHeight()/2 - 4, getHeight()/2 + 3, getHeight()/2 + 3};
                    g2d.fillPolygon(x, y, 3);
                }
            };
            JButton moveDown = new JButton("") {
                @Override protected void paintComponent(Graphics g) {
                    super.paintComponent(g); Graphics2D g2d = (Graphics2D) g;
                    g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2d.setColor(isEnabled() ? Color.BLACK : Color.GRAY);
                    int[] x = {getWidth()/2, getWidth()/2 - 5, getWidth()/2 + 5};
                    int[] y = {getHeight()/2 + 4, getHeight()/2 - 3, getHeight()/2 - 3};
                    g2d.fillPolygon(x, y, 3);
                }
            };
            JButton moveLeft = new JButton("") {
                @Override protected void paintComponent(Graphics g) {
                    super.paintComponent(g); Graphics2D g2d = (Graphics2D) g;
                    g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2d.setColor(isEnabled() ? Color.BLACK : Color.GRAY);
                    int[] x = {getWidth()/2 - 4, getWidth()/2 + 3, getWidth()/2 + 3};
                    int[] y = {getHeight()/2, getHeight()/2 - 5, getHeight()/2 + 5};
                    g2d.fillPolygon(x, y, 3);
                }
            };
            JButton moveRight = new JButton("") {
                @Override protected void paintComponent(Graphics g) {
                    super.paintComponent(g); Graphics2D g2d = (Graphics2D) g;
                    g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2d.setColor(isEnabled() ? Color.BLACK : Color.GRAY);
                    int[] x = {getWidth()/2 + 4, getWidth()/2 - 3, getWidth()/2 - 3};
                    int[] y = {getHeight()/2, getHeight()/2 - 5, getHeight()/2 + 5};
                    g2d.fillPolygon(x, y, 3);
                }
            };

            Dimension moveBtnSize = new Dimension(24, 20);
            moveUp.setPreferredSize(moveBtnSize); moveDown.setPreferredSize(moveBtnSize);
            moveLeft.setPreferredSize(moveBtnSize); moveRight.setPreferredSize(moveBtnSize);

            moveUp.addActionListener(e -> { 
                saveToUndoStack();
                layer.setOffsetY(layer.getOffsetY() - ((e.getModifiers() & ActionEvent.SHIFT_MASK) != 0 ? 10 : 1)); 
                moveValueLabel.setText("位置: (X: " + layer.getOffsetX() + ", Y: " + layer.getOffsetY() + ")");
                onRepaintRequested.run(); 
            });
            moveDown.addActionListener(e -> { 
                saveToUndoStack();
                layer.setOffsetY(layer.getOffsetY() + ((e.getModifiers() & ActionEvent.SHIFT_MASK) != 0 ? 10 : 1)); 
                moveValueLabel.setText("位置: (X: " + layer.getOffsetX() + ", Y: " + layer.getOffsetY() + ")");
                onRepaintRequested.run(); 
            });
            moveLeft.addActionListener(e -> { 
                saveToUndoStack();
                layer.setOffsetX(layer.getOffsetX() - ((e.getModifiers() & ActionEvent.SHIFT_MASK) != 0 ? 10 : 1)); 
                moveValueLabel.setText("位置: (X: " + layer.getOffsetX() + ", Y: " + layer.getOffsetY() + ")");
                onRepaintRequested.run(); 
            });
            moveRight.addActionListener(e -> { 
                saveToUndoStack();
                layer.setOffsetX(layer.getOffsetX() + ((e.getModifiers() & ActionEvent.SHIFT_MASK) != 0 ? 10 : 1)); 
                moveValueLabel.setText("位置: (X: " + layer.getOffsetX() + ", Y: " + layer.getOffsetY() + ")");
                onRepaintRequested.run(); 
            });

            mGbc.gridx = 1; mGbc.gridy = 0; movePanel.add(moveUp, mGbc);
            mGbc.gridx = 0; mGbc.gridy = 1; movePanel.add(moveLeft, mGbc);
            mGbc.gridx = 2; mGbc.gridy = 1; movePanel.add(moveRight, mGbc);
            mGbc.gridx = 1; mGbc.gridy = 2; movePanel.add(moveDown, mGbc);

            JLabel hintLabel = new JLabel("※Shift+クリックで10dot移動");
            hintLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 9));
            hintLabel.setForeground(Color.GRAY);
            hintLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

            moveWrapper.add(moveValueLabel);
            moveWrapper.add(Box.createVerticalStrut(2));
            moveWrapper.add(movePanel);
            moveWrapper.add(Box.createVerticalStrut(2));
            moveWrapper.add(hintLabel);

            // 右端のシステムボタン群の配置
            JPanel systemBtnPanel = new JPanel(new GridLayout(2, 2, 2, 2));
            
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

            // 【新規追加】レイヤー毎の個別リセットボタン
            JButton localResetBtn = new JButton("クリア");
            localResetBtn.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            localResetBtn.setBackground(new Color(230, 230, 230));
            localResetBtn.addActionListener(e -> {
                saveToUndoStack(); // リセット前の数値を履歴へ保存
                layer.setParallax(0);
                layer.setOffsetX(0);
                layer.setOffsetY(0);
                onRepaintRequested.run();
                refreshControlPanel(); // スライダー位置や数値表示を0に更新するため行UIをリフレッシュ
            });

            JButton upBtn = new JButton("↑");
            upBtn.setPreferredSize(new Dimension(52, 25));
            upBtn.setEnabled(index > 0);
            upBtn.addActionListener(e -> {
                saveToUndoStack();
                StereoLayer target = layers.remove(index);
                layers.add(index - 1, target);
                refreshControlPanel(); 
                onRepaintRequested.run();
            });

            JButton downBtn = new JButton("↓");
            downBtn.setPreferredSize(new Dimension(52, 25));
            downBtn.setEnabled(index < layers.size() - 1);
            downBtn.addActionListener(e -> {
                saveToUndoStack();
                StereoLayer target = layers.remove(index);
                layers.add(index + 1, target);
                refreshControlPanel(); 
                onRepaintRequested.run();
            });

            // 2×2のグリッド内に綺麗に4つのボタンを配置
            systemBtnPanel.add(swapBtn);
            systemBtnPanel.add(localResetBtn); // 空白だった右上のマスに配置
            systemBtnPanel.add(upBtn);
            systemBtnPanel.add(downBtn);

            actionContainer.add(moveWrapper);
            actionContainer.add(systemBtnPanel);
            setPanel.add(actionContainer, gbc);

            final JSlider finalSlider = parallaxSlider;
            StereoDragAndDropHandler.attach(setPanel, layer, parentFrame, () -> {
                saveToUndoStack();
                onRepaintRequested.run();
                refreshControlPanel(); 
            });
            
            scrollContainer.add(setPanel);
            scrollContainer.add(Box.createVerticalStrut(8));
        }

        scrollContainer.revalidate();
        scrollContainer.repaint();
    }


//*********************************************

    // 編集後画像のエクスポート処理 (実寸・重ね合わせ順序に準じた本来のアルファブレンド ＋ 保存パス記憶 ＋ 補助点ビジュアル完全同期)
    private void exportCombinedImages() {
        int maxW = 1, maxH = 1, minX = 0, maxX = 1;
        for (StereoLayer layer : layers) {
            if (layer.getLeftImg() != null) { maxW = Math.max(maxW, layer.getLeftImg().getWidth()); maxH = Math.max(maxH, layer.getLeftImg().getHeight()); }
            if (layer.getRightImg() != null) { maxW = Math.max(maxW, layer.getRightImg().getWidth()); maxH = Math.max(maxH, layer.getRightImg().getHeight()); }
        }
        for (StereoLayer layer : layers) {
            if (layer.getRightImg() != null) { minX = Math.min(minX, layer.getParallax()); maxX = Math.max(maxX, maxW + layer.getParallax()); }
        }
        int workW = maxX - minX;
        int alignX = -minX;
        int cx = alignX + maxW / 2;
        int cy = maxH / 2;

        // 左側統合画像の生成 (実寸ベース・ペイントソフト型アルファブレンド)
        BufferedImage finalLeft = new BufferedImage(workW, maxH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gL = finalLeft.createGraphics();
        for (int i = layers.size() - 1; i >= 0; i--) {
            StereoLayer layer = layers.get(i);
            if (layer.getLeftImg() != null) {
                gL.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1.0f));
                int iw = layer.getLeftImg().getWidth(), ih = layer.getLeftImg().getHeight();
                gL.drawImage(layer.getLeftImg(), cx - (iw / 2) + layer.getOffsetX(), cy - (ih / 2) + layer.getOffsetY(), null);
            }
        }
        gL.dispose();

        // 右側統合画像の生成 (実寸ベース・ペイントソフト型アルファブレンド ＋ 視差)
        BufferedImage finalRight = new BufferedImage(workW, maxH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gR = finalRight.createGraphics();
        for (int i = layers.size() - 1; i >= 0; i--) {
            StereoLayer layer = layers.get(i);
            if (layer.getRightImg() != null) {
                gR.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1.0f));
                int iw = layer.getRightImg().getWidth(), ih = layer.getRightImg().getHeight();
                gR.drawImage(layer.getRightImg(), cx - (iw / 2) + layer.getParallax() + layer.getOffsetX(), cy - (ih / 2) + layer.getOffsetY(), null);
            }
        }
        gR.dispose();

        // 左右結合画像への補助点追加確認
        String[] options = {"補助点あり (With Dots)", "補助点なし (No Dots)"};
        int dotChoice = JOptionPane.showOptionDialog(this, "左右結合画像に立体視用の補助点を含めますか？", 
                "補助点の選択", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options);
        if (dotChoice == JOptionPane.CLOSED_OPTION) return;

        // 画面表示（高さ24px）と比率を合わせるため、実寸出力時も高さ24px分の領域を上部に確保
        int padTop = (dotChoice == 0) ? 24 : 0;
        BufferedImage combined = new BufferedImage(workW * 2, maxH + padTop, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gC = combined.createGraphics();
        
        gC.setColor(new Color(25, 25, 25)); 
        gC.fillRect(0, 0, combined.getWidth(), combined.getHeight());
        gC.drawImage(finalLeft, 0, padTop, null);
        gC.drawImage(finalRight, workW, padTop, null);

        if (dotChoice == 0) {
            gC.setColor(new Color(200, 200, 200)); // 画面と完全に同じ明るいグレー
            gC.fillRect(0, 0, combined.getWidth(), padTop); // 全幅をフラットに塗りつぶし

            int dlX = workW / 2;
            int drX = workW + workW / 2;
            int dY = padTop / 2;

            drawStereoDot(gC, dlX, dY);
            drawStereoDot(gC, drX, dY);
        }
        gC.dispose();

        // 保存先ファイルダイアログの表示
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
