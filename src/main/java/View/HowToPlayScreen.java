package View;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Image;
import java.net.URL;

/** Player guide for Easy, Medium, Hard, and planned rules. */
public final class HowToPlayScreen extends JPanel {

    private static final Color PURPLE = new Color(27, 12, 49);
    private static final Color PANEL_PURPLE = new Color(43, 22, 65);
    private static final Color GOLD = new Color(236, 187, 91);

    private static final String GUIDE = """
            <html>
            <head>
              <style type="text/css">
                body { font-family: SansSerif; font-size: 16px; color: #fff3cf; background-color: #2b1641; }
                h2 { font-family: Georgia, Serif; font-size: 22px; color: #ffda91; margin-top: 16px; margin-bottom: 6px; }
                p { margin-top: 0; margin-bottom: 8px; }
                .formula { color: #ffda91; font-weight: bold; }
              </style>
            </head>
            <body>
              <h2>Game Objective</h2>
              <p>Move all four of your pieces from your castle, around the board, and into the final home square
              at the end of your colour's home lane.</p>

              <h2>Starting a Game</h2>
              <p>Select <b>New Game</b>, choose 2–4 players, enter their names, and give each player a different colour.
              Choose <b>Easy</b>, <b>Medium</b>, or <b>Hard</b>, then select <b>Start Game</b>.</p>

              <h2>Basic Dice Rules</h2>
              <p>The Regular Dice rolls 1–6. A Regular 6 lets you place one piece from your castle on your
              start square, or lets you move a piece already on the board if you have a legal move. A piece leaving the castle
              stops on its start square. If none of your pieces are on the board and you roll 1–5, the turn passes.</p>
              <p>A Regular 6 grants an extra roll, including when a block or zero shared-track steps leaves
              you without a move. The turn passes if you finish all four pieces, if all your unfinished pieces
              would overshoot final home, or if you roll a third consecutive 6. The third 6 is canceled.</p>

              <h2>Moving Pieces</h2>
              <p>Roll the dice and select one of your highlighted pieces. Pieces move clockwise and follow
              arrows of their own colour. To reach final home, your move must match the steps still needed.
              If the roll would take a piece past final home, choose another legal piece. If you have no legal move
              on a roll of 1–5, the turn passes.</p>

              <h2>Captures and Protection</h2>
              <p>Landing on an unprotected track square occupied by exactly one opponent piece
              sends it back to its castle. Stars protect pieces from capture on all boards, as do # start squares.
              Surprise squares also protect pieces in Medium and Hard.</p>
              <p>A Double Block forms when at least two pieces of the same player share any square.
              Opponents cannot land on or pass through it in either direction.
              If none of your pieces can make a full move, you may move an eligible piece to the square
              immediately before a block, provided it moves at least one step.
              Moving one piece out of a pair breaks the block.</p>

              <h2>Difficulty Levels</h2>
              <p><b>Easy</b> is available now and uses the Regular Dice (1–6).</p>
              <p><b>Medium</b> is available now and adds the Boost Dice (1–3) to the Regular Dice.
              <b>Hard</b> is available now and uses the UltraBoost Dice (1–6) with the Regular Dice.</p>
              <p class="formula">Shared-track movement = Regular Dice × (Multiplier Die − 1)</p>
              <p>A piece starting on the shared track uses this distance for its whole move, including when it enters home.
              A piece already on its home track moves by the Regular Dice alone. You can choose any highlighted piece.
              A multiplier die showing 1 gives zero shared-track steps, and home-track pieces can still move.
              Only the Regular Dice determines castle exit. A Regular 6 can release a piece even when the
              multiplier gives zero shared-track steps.</p>

              <h2>Special Squares</h2>
              <p>A # on a coloured track square marks that colour's start. Coloured arrows guide matching pieces
              into their home lanes and, on Medium and Hard, onto the next inner track. The last coloured
              square in each home lane is final home.</p>
              <p>Question squares (?) draw a random question when a piece lands on them.
              Green is easy, yellow is medium, and red is hard. A correct answer moves the piece forward and
              a wrong answer moves it back by 1, 2, or 3 steps for the respective level.
              Question squares offer no protection.</p>
              <p>Surprise squares trigger a random effect on landing. A piece might go straight
              to final home, return to its castle, or move back three steps. The effect can also skip the player's
              next turn, move a selected opponent piece back by half a Regular roll rounded up, or grant a
              Regular and UltraBoost roll regardless of the current streak of sixes.</p>
              <p>Movement from an effect follows normal route limits and Double Blocks. Landing on a question
              or surprise square triggers it, including after moving forward or backward from another effect.
              If an opponent's piece lands on a special square, its owner resolves the effect.</p>

              <h2>Winning and Final Rankings</h2>
              <p>A player finishes when all four of their pieces reach final home.
              The first to finish wins, followed by the other finishers in order. The game ends when only one player
              is still unfinished, and that player ranks last.</p>
            </body>
            </html>
            """;

    public HowToPlayScreen(Runnable onBack) {
        this(onBack, null);
    }

    public HowToPlayScreen(Runnable onBack, Runnable onPractice) {
        setLayout(new BorderLayout(0, 16));
        setBackground(PURPLE);
        setBorder(new EmptyBorder(22, 32, 24, 32));

        JLabel title = new JLabel("How to Play");
        title.setFont(new Font("Georgia", Font.BOLD, 32));
        title.setForeground(GOLD);
        URL rabbit = HowToPlayScreen.class.getResource("/rabbit_logo.png");
        if (rabbit != null) {
            Image logo = new ImageIcon(rabbit).getImage().getScaledInstance(54, -1, Image.SCALE_SMOOTH);
            title.setIcon(new ImageIcon(logo));
            title.setIconTextGap(12);
        }

        JButton back = new HomeScreen.RoyalButton("Back to Home");
        back.setPreferredSize(new Dimension(136, 42));
        back.addActionListener(event -> onBack.run());

        JPanel header = new JPanel(new BorderLayout(16, 0));
        header.setOpaque(false);
        header.add(title, BorderLayout.CENTER);
        JPanel actions = new JPanel(new BorderLayout(10, 0));
        actions.setOpaque(false);
        if (onPractice != null) {
            JButton practice = TutorialScreen.button("Start Tutorial", true);
            practice.setPreferredSize(new Dimension(195, 46));
            practice.addActionListener(event -> onPractice.run());
            actions.add(practice, BorderLayout.CENTER);
        }
        actions.add(back, BorderLayout.EAST);
        header.add(actions, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JEditorPane content = new JEditorPane("text/html", GUIDE);
        content.setEditable(false);
        content.setBackground(PANEL_PURPLE);
        content.setBorder(new EmptyBorder(4, 24, 16, 24));
        content.getAccessibleContext().setAccessibleName("How to Play instructions");
        content.setCaretPosition(0);

        JScrollPane scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createLineBorder(GOLD, 1, true));
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        add(scroll, BorderLayout.CENTER);
    }
}
