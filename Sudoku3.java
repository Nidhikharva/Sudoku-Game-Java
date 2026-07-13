import java.awt.*;
import java.awt.event.*;
import java.util.*;

public class Sudoku3 extends Frame implements ActionListener {
    // Board data
    private TextField[][] cells = new TextField[9][9];
    private int[][] solution = new int[9][9];
    private int[][] puzzle = new int[9][9];
    private boolean[][] isClue = new boolean[9][9];

    // UI
    private Label messageLabel = new Label("Sudoku Game", Label.CENTER);
    private Label timerLabel = new Label("Time: 00:00", Label.CENTER);
    private Label scoreLabel = new Label("Best: --:--", Label.CENTER);

    private Button restartButton = new Button("Restart");
    private Button solveButton = new Button("Solution");
    private Button hintButton = new Button("Hint");
    private Button themeButton = new Button("Theme");
    private Button undoButton = new Button("Undo");
    private Button redoButton = new Button("Redo");

    // State
    private Random rand = new Random();
    private boolean darkTheme = false;
    private java.util.Timer gameTimer = null;
    private int elapsedSeconds = 0;
    private int bestTime = Integer.MAX_VALUE;

    // Undo/Redo
    private static class Move {
        int r, c, oldVal, newVal;
        Move(int r, int c, int oldVal, int newVal) {
            this.r = r; this.c = c; this.oldVal = oldVal; this.newVal = newVal;
        }
    }
    private Stack<Move> undoStack = new Stack<Move>();
    private Stack<Move> redoStack = new Stack<Move>();

    public Sudoku3() {
        setTitle("Sudoku AWT");
        setSize(680, 720);
        setLayout(new BorderLayout());

        // Header
        Panel header = new Panel(new GridLayout(1, 3));
        header.setBackground(new Color(180, 200, 230));
        Label lbl1 = messageLabel; lbl1.setForeground(new Color(40, 40, 80));
        Label lbl2 = timerLabel;   lbl2.setForeground(new Color(40, 40, 80));
        Label lbl3 = scoreLabel;   lbl3.setForeground(new Color(40, 40, 80));
        header.add(lbl1); header.add(lbl2); header.add(lbl3);

        // Grid
        Panel grid = new Panel(new GridLayout(9, 9));
        Font font = new Font("SansSerif", Font.BOLD, 20);
        for (int r = 0; r < 9; r++) {
            for (int c = 0; c < 9; c++) {
                final int rr = r, cc = c;
                TextField tf = new TextField();
                tf.setFont(font);
                tf.setBackground(Color.white);
                tf.setForeground(Color.black);
                tf.addActionListener(new ActionListener() {
                    public void actionPerformed(ActionEvent e) {
                        handleInput(cells[rr][cc], rr, cc);
                    }
                });
                cells[r][c] = tf;
                grid.add(tf);
            }
        }

        // Buttons
        Panel buttons = new Panel(new FlowLayout(FlowLayout.CENTER, 10, 10));
        Button[] btns = new Button[]{restartButton, solveButton, hintButton, themeButton, undoButton, redoButton};
        Color btnBg = new Color(200, 220, 240);
        for (int i = 0; i < btns.length; i++) {
            btns[i].addActionListener(this);
            btns[i].setFont(new Font("SansSerif", Font.BOLD, 16));
            btns[i].setBackground(btnBg);
            btns[i].setForeground(Color.black);
            buttons.add(btns[i]);
        }

        add(header, BorderLayout.NORTH);
        add(grid, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);

        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                dispose();
                System.exit(0);
            }
        });

        // Start - run puzzle generation on background thread
        generatePuzzleBackground();
        startTimer();
        setVisible(true);
    }

    // Handle input in a cell
    private void handleInput(TextField tf, int r, int c) {
        String t = tf.getText().trim();
        if (!t.matches("[1-9]")) {
            tf.setBackground(new Color(255, 180, 180));
            showMessage("Please enter 1-9");
            return;
        }
        int val = Integer.parseInt(t);
        int old = puzzle[r][c];

        if (isClue[r][c]) {
            tf.setText(String.valueOf(puzzle[r][c]));
            showMessage("This is a clue cell");
            return;
        }

        if (val == solution[r][c]) {
            tf.setBackground(new Color(180, 255, 200));
            puzzle[r][c] = val;
            pushMove(r, c, old, val);
            clearRedo();
            checkWin();
        } else {
            tf.setBackground(new Color(255, 200, 200));
            puzzle[r][c] = val; // keep user's attempt visible
            pushMove(r, c, old, val);
            clearRedo();
            showMessage("Not correct yet");
        }
    }

    // Undo/Redo helpers
    private void pushMove(int r, int c, int oldVal, int newVal) {
        undoStack.push(new Move(r, c, oldVal, newVal));
    }
    private void clearRedo() { redoStack.clear(); }

    private void performUndo() {
        if (undoStack.isEmpty()) {
            showMessage("Nothing to undo");
            return;
        }
        Move m = undoStack.pop();
        redoStack.push(new Move(m.r, m.c, m.newVal, m.oldVal));
        puzzle[m.r][m.c] = m.oldVal;
        TextField tf = cells[m.r][m.c];
        if (m.oldVal == 0) {
            tf.setText("");
            tf.setBackground(baseColor(m.r, m.c));
        } else {
            tf.setText(String.valueOf(m.oldVal));
            tf.setBackground(new Color(180, 255, 200));
        }
        tf.setEditable(!isClue[m.r][m.c]);
        tf.setForeground(Color.black);
        showMessage("Undo done");
    }

    private void performRedo() {
        if (redoStack.isEmpty()) {
            showMessage("Nothing to redo");
            return;
        }
        Move m = redoStack.pop();
        undoStack.push(new Move(m.r, m.c, m.oldVal, m.newVal));
        puzzle[m.r][m.c] = m.newVal;
        TextField tf = cells[m.r][m.c];
        tf.setText(m.newVal == 0 ? "" : String.valueOf(m.newVal));
        tf.setEditable(!isClue[m.r][m.c]);
        tf.setForeground(Color.black);
        tf.setBackground(new Color(180, 255, 200));
        showMessage("Redo done");
        checkWin();
    }

    // Generate full random solution (backtracking)
    private void generateSolution() {
        for (int r = 0; r < 9; r++) Arrays.fill(solution[r], 0);
        fill(0, 0);
    }
    private boolean fill(int r, int c) {
        if (r == 9) return true;
        int nr = (c == 8) ? r + 1 : r;
        int nc = (c + 1) % 9;
        int[] nums = new int[]{1,2,3,4,5,6,7,8,9};
        // shuffle
        for (int i = nums.length - 1; i > 0; i--) {
            int j = rand.nextInt(i + 1);
            int tmp = nums[i]; nums[i] = nums[j]; nums[j] = tmp;
        }
        for (int i = 0; i < nums.length; i++) {
            int v = nums[i];
            if (safe(r, c, v)) {
                solution[r][c] = v;
                if (fill(nr, nc)) return true;
                solution[r][c] = 0;
            }
        }
        return false;
    }
    private boolean safe(int r, int c, int v) {
        for (int i = 0; i < 9; i++) {
            if (solution[r][i] == v || solution[i][c] == v) return false;
        }
        int br = (r / 3) * 3, bc = (c / 3) * 3;
        for (int i = br; i < br + 3; i++) {
            for (int j = bc; j < bc + 3; j++) {
                if (solution[i][j] == v) return false;
            }
        }
        return true;
    }

    // Build puzzle from solution (now generated on background thread to keep UI responsive)
    private void generatePuzzleBackground() {
        Thread generator = new Thread(() -> {
            try {
                // heavy work: generate full solution
                generateSolution();

                // initialize puzzle arrays
                for (int r = 0; r < 9; r++) {
                    for (int c = 0; c < 9; c++) {
                        puzzle[r][c] = 0;
                        isClue[r][c] = false;
                    }
                }

                // place clues ~40%
                for (int r = 0; r < 9; r++) {
                    for (int c = 0; c < 9; c++) {
                        if (rand.nextInt(100) < 40) {
                            puzzle[r][c] = solution[r][c];
                            isClue[r][c] = true;
                        } else {
                            puzzle[r][c] = 0;
                            isClue[r][c] = false;
                        }
                    }
                }

                // Once generation done, update UI on AWT thread
                EventQueue.invokeLater(() -> updateUIAfterGeneration());
            } catch (Exception ex) {
                EventQueue.invokeLater(() -> showMessage("Error generating puzzle: " + safeMsg(ex)));
            }
        }, "PuzzleGenerator");
        generator.setDaemon(true);
        generator.start();
    }

    // Called on AWT thread after generation is complete
    private void updateUIAfterGeneration() {
        for (int r = 0; r < 9; r++) {
            for (int c = 0; c < 9; c++) {
                TextField tf = cells[r][c];
                Color base = baseColor(r, c);
                if (isClue[r][c]) {
                    tf.setText(String.valueOf(puzzle[r][c]));
                    tf.setEditable(false);
                    tf.setBackground(new Color(200, 220, 255)); // clue color
                    tf.setForeground(Color.black);
                } else {
                    tf.setText("");
                    tf.setEditable(true);
                    tf.setBackground(base);
                    tf.setForeground(Color.black);
                }
            }
        }
        showMessage("New puzzle ready");
        resetTimerUI();
        clearStacks();
    }

    // Subgrid base color (readability)
    private Color baseColor(int r, int c) {
        boolean alt = ((r / 3) + (c / 3)) % 2 == 0;
        return alt ? new Color(245, 245, 255) : new Color(255, 255, 255);
    }

    // Timer
    private void startTimer() {
        stopTimer();
        elapsedSeconds = 0;
        timerLabel.setText("Time: 00:00");
        gameTimer = new java.util.Timer(true);
        gameTimer.scheduleAtFixedRate(new TimerTask() {
            public void run() {
                elapsedSeconds++;
                EventQueue.invokeLater(new Runnable() {
                    public void run() {
                        timerLabel.setText("Time: " + fmt(elapsedSeconds));
                    }
                });
            }
        }, 1000, 1000);
    }
    private void stopTimer() {
        if (gameTimer != null) {
            gameTimer.cancel();
            gameTimer = null;
        }
    }
    private void resetTimerUI() {
        elapsedSeconds = 0;
        timerLabel.setText("Time: 00:00");
        if (gameTimer == null) startTimer();
    }
    private String fmt(int s) {
        int m = s / 60, ss = s % 60;
        String mm = (m < 10 ? "0" : "") + m;
        String sss = (ss < 10 ? "0" : "") + ss;
        return mm + ":" + sss;
    }

    // Win check
    private void checkWin() {
        for (int r = 0; r < 9; r++)
            for (int c = 0; c < 9; c++)
                if (puzzle[r][c] != solution[r][c]) return;

        stopTimer();
        showMessage("Solved in " + fmt(elapsedSeconds));
        if (elapsedSeconds < bestTime) {
            bestTime = elapsedSeconds;
            scoreLabel.setText("Best: " + fmt(bestTime));
        }
        // lock and celebrate
        for (int r = 0; r < 9; r++) {
            for (int c = 0; c < 9; c++) {
                TextField tf = cells[r][c];
                tf.setEditable(false);
                tf.setBackground(new Color(180, 255, 200));
            }
        }
    }

    // Hint: fill one random empty cell
    private void giveHint() {
        ArrayList<int[]> empties = new ArrayList<int[]>();
        for (int r = 0; r < 9; r++)
            for (int c = 0; c < 9; c++)
                if (puzzle[r][c] == 0) empties.add(new int[]{r, c});
        if (empties.isEmpty()) {
            showMessage("No empty cells for hint");
            return;
        }
        int[] pick = empties.get(rand.nextInt(empties.size()));
        int r = pick[0], c = pick[1];
        int old = puzzle[r][c];
        int val = solution[r][c];
        puzzle[r][c] = val;

        TextField tf = cells[r][c];
        tf.setText(String.valueOf(val));
        tf.setBackground(new Color(180, 255, 200));
        tf.setForeground(Color.black);

        pushMove(r, c, old, val);
        clearRedo();
        showMessage("Hint placed at (" + (r + 1) + "," + (c + 1) + ")");
        checkWin();
    }

    // Theme toggle
    private void toggleTheme() {
        darkTheme = !darkTheme;
        Color bg = darkTheme ? new Color(30, 30, 40) : new Color(240, 245, 250);
        Color fg = darkTheme ? new Color(230, 230, 240) : new Color(40, 40, 80);
        setBackground(bg);
        messageLabel.setBackground(bg);
        timerLabel.setBackground(bg);
        scoreLabel.setBackground(bg);
        messageLabel.setForeground(fg);
        timerLabel.setForeground(fg);
        scoreLabel.setForeground(fg);

        for (int r = 0; r < 9; r++) {
            for (int c = 0; c < 9; c++) {
                TextField tf = cells[r][c];
                if (isClue[r][c] && tf.getText().length() > 0) {
                    tf.setBackground(darkTheme ? new Color(20, 40, 70) : new Color(200, 220, 255));
                    tf.setForeground(darkTheme ? new Color(220, 220, 255) : Color.black);
                } else {
                    tf.setBackground(darkTheme ? new Color(50, 50, 70) : baseColor(r, c));
                    tf.setForeground(darkTheme ? new Color(220, 220, 230) : Color.black);
                }
            }
        }
        showMessage(darkTheme ? "Dark theme on" : "Light theme on");
    }

    // Actions
    public void actionPerformed(ActionEvent e) {
        String cmd = e.getActionCommand();
        if ("Restart".equals(cmd)) { generatePuzzleBackground(); startTimer(); return; }
        if ("Solution".equals(cmd)) {
            for (int r = 0; r < 9; r++)
                for (int c = 0; c < 9; c++) {
                    cells[r][c].setText(String.valueOf(solution[r][c]));
                    cells[r][c].setEditable(false);
                    cells[r][c].setBackground(Color.black);
                    cells[r][c].setForeground(Color.cyan);
                    puzzle[r][c] = solution[r][c];
                }
            stopTimer();
            showMessage("Solution revealed");
            return;
        }
        if ("Hint".equals(cmd)) { giveHint(); return; }
        if ("Theme".equals(cmd)) { toggleTheme(); return; }
        if ("Undo".equals(cmd)) { performUndo(); return; }
        if ("Redo".equals(cmd)) { performRedo(); return; }
    }

    // Message
    private void showMessage(String msg) {
        if (EventQueue.isDispatchThread()) {
            messageLabel.setText(msg);
        } else {
            EventQueue.invokeLater(new Runnable() {
                public void run() { messageLabel.setText(msg); }
            });
        }
    }

    // Misc
    private void clearStacks() {
        undoStack.clear();
        redoStack.clear();
    }

    private String safeMsg(Exception ex) {
        return (ex.getMessage() != null && !ex.getMessage().isEmpty()) ? ex.getMessage() : ex.getClass().getSimpleName();
    }

    // Main
    public static void main(String[] args) {
        new Sudoku3();
    }
}