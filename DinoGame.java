import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;
import javax.imageio.ImageIO;
import javax.sound.sampled.*;

public class DinoGame extends JPanel implements ActionListener, KeyListener {
    // --- 游戏设置 ---
    private static final int WIDTH = 1000; // 稍微把屏幕加宽一点，视野更好
    private static final int HEIGHT = 500; // 稍微把屏幕加高一点，容纳大恐龙
    private static final int GROUND_Y = 400; // 地面高度也相应下移
    private static final int FPS = 60;

    // --- 状态变量 ---
    private boolean isRunning = true;
    private boolean isGameOver = false;
    private int score = 0;
    private int gameSpeed = 8;

    // --- 对象 ---
    private Dino dino;
    private ArrayList<Obstacle> obstacles;
    private Timer timer;
    private int backgroundX = 0;

    // --- 资源 ---
    private BufferedImage imgDinoRun, imgDinoDuck, imgCactus, imgBird;
    private Clip soundJump, soundDie, soundScore;

    public DinoGame() {
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setBackground(Color.WHITE);
        setFocusable(true);
        addKeyListener(this);

        loadResources();
        resetGame();

        timer = new Timer(1000 / FPS, this);
        timer.start();
    }

    private void loadResources() {
        try {
            // 请确保图片文件名正确
            imgDinoRun = loadImg("dino.png");
            imgDinoDuck = loadImg("dino_duck.png");
            imgCactus = loadImg("cactus.png");
            imgBird = loadImg("bird.png");

            soundJump = loadAudio("jump.wav");
            soundDie = loadAudio("die.wav");
            soundScore = loadAudio("check.wav");
        } catch (Exception e) {
            System.out.println("部分资源未找到，将使用默认色块。");
        }
    }

    private BufferedImage loadImg(String path) {
        try { return ImageIO.read(new File(path)); } catch (IOException e) { return null; }
    }

    private Clip loadAudio(String path) {
        try {
            AudioInputStream ais = AudioSystem.getAudioInputStream(new File(path));
            Clip clip = AudioSystem.getClip();
            clip.open(ais);
            return clip;
        } catch (Exception e) { return null; }
    }

    private void playSound(Clip clip) {
        if (clip != null) {
            clip.setFramePosition(0);
            clip.start();
        }
    }

    private void resetGame() {
        dino = new Dino();
        obstacles = new ArrayList<>();
        score = 0;
        gameSpeed = 8;
        isGameOver = false;
        isRunning = true;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (isRunning && !isGameOver) {
            updateGame();
        }
        repaint();
    }

    private void updateGame() {
        dino.update();

        // 生成障碍物逻辑
        if (obstacles.isEmpty() ||
                obstacles.get(obstacles.size() - 1).x < WIDTH - (new Random().nextInt(400) + 400)) { // 增加生成间距

            int type = (new Random().nextInt(100) < 15) ? 1 : 0;
            obstacles.add(new Obstacle(type));
        }

        Iterator<Obstacle> it = obstacles.iterator();
        while (it.hasNext()) {
            Obstacle obs = it.next();
            obs.update(gameSpeed);

            // --- 碰撞检测优化 ---
            // getBounds() 现在返回的是缩小的碰撞框，更宽容
            if (dino.getBounds().intersects(obs.getBounds())) {
                isGameOver = true;
                playSound(soundDie);
            }

            if (obs.x + obs.width < 0) {
                it.remove();
                score++;
                if (score % 50 == 0) {
                    gameSpeed++;
                    playSound(soundScore);
                }
            }
        }

        backgroundX -= gameSpeed;
        if (backgroundX <= -WIDTH) backgroundX = 0;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        // 画地面
        g.setColor(Color.GRAY);
        g.drawLine(backgroundX, GROUND_Y, backgroundX + WIDTH, GROUND_Y);
        g.drawLine(backgroundX + WIDTH, GROUND_Y, backgroundX + WIDTH * 2, GROUND_Y);

        dino.draw(g);

        for (Obstacle obs : obstacles) {
            obs.draw(g);
        }

        g.setColor(Color.BLACK);
        g.setFont(new Font("Arial", Font.BOLD, 20));
        g.drawString("Score: " + score, 20, 30);

        if (isGameOver) {
            g.setColor(Color.RED);
            g.setFont(new Font("Arial", Font.BOLD, 50));
            String msg = "GAME OVER";
            int textWidth = g.getFontMetrics().stringWidth(msg);
            g.drawString(msg, WIDTH / 2 - textWidth / 2, HEIGHT / 2);

            g.setFont(new Font("Arial", Font.PLAIN, 20));
            String sub = "Press SPACE to Restart";
            int subWidth = g.getFontMetrics().stringWidth(sub);
            g.drawString(sub, WIDTH / 2 - subWidth / 2, HEIGHT / 2 + 40);
        }
    }

    @Override
    public void keyPressed(KeyEvent e) {
        int key = e.getKeyCode();
        if (isGameOver) {
            if (key == KeyEvent.VK_SPACE) resetGame();
            return;
        }
        if (key == KeyEvent.VK_SPACE || key == KeyEvent.VK_UP) {
            if (dino.jump()) playSound(soundJump);
        }
        if (key == KeyEvent.VK_DOWN) {
            dino.duck(true);
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.VK_DOWN) {
            dino.duck(false);
        }
    }
    @Override public void keyTyped(KeyEvent e) {}

    // ==========================================
    //  Dino 类 (已修改：超大尺寸)
    // ==========================================
    class Dino {
        int x = 50, y = GROUND_Y;

        // --- 核心修改：尺寸放大 2.5 倍 ---
        // 原始是 40x60 -> 现在是 100x150
        // 这样你的脸部细节就能看得很清楚了
        final int RUN_W = 100;
        final int RUN_H = 150;

        // 下蹲尺寸 (变宽变矮)
        final int DUCK_W = 150;
        final int DUCK_H = 80;

        int width = RUN_W, height = RUN_H;

        double velocityY = 0;
        double gravity = 0.8; // 重力

        boolean isJumping = false;
        boolean isDucking = false;

        void update() {
            if (isJumping) {
                velocityY += gravity;
                y += velocityY;

                // 落地逻辑
                if (y >= GROUND_Y - height) {
                    y = GROUND_Y - height;
                    isJumping = false;
                    velocityY = 0;
                }
            }
        }

        boolean jump() {
            if (!isJumping && !isDucking) {
                // 因为身体变大了，需要跳得更高一点，稍微增加力度
                velocityY = -22;
                isJumping = true;
                return true;
            }
            return false;
        }

        void duck(boolean ducking) {
            if (isJumping) return;

            isDucking = ducking;
            if (isDucking) {
                width = DUCK_W; height = DUCK_H;
                y = GROUND_Y - height;
            } else {
                width = RUN_W; height = RUN_H;
                y = GROUND_Y - height;
            }
        }

        void draw(Graphics g) {
            if (isDucking) {
                if (imgDinoDuck != null) g.drawImage(imgDinoDuck, x, y, width, height, null);
                else { g.setColor(new Color(50, 50, 150)); g.fillRect(x, y, width, height); }
            } else {
                if (imgDinoRun != null) g.drawImage(imgDinoRun, x, y, width, height, null);
                else { g.setColor(Color.DARK_GRAY); g.fillRect(x, y, width, height); }
            }
        }

        Rectangle getBounds() {
            // --- 碰撞箱优化 ---
            // 恐龙很大，但为了手感好，我们把判定框稍微缩小一点
            // 比如：虽然图是100宽，但只要中间80撞到才算死
            int paddingX = 15;
            int paddingY = 10;
            return new Rectangle(x + paddingX, y + paddingY, width - 2 * paddingX, height - paddingY);
        }
    }

    // ==========================================
    //  Obstacle 类 (稍微调整了生成位置)
    // ==========================================
    class Obstacle {
        int x, y, width, height;
        int type;

        public Obstacle(int type) {
            this.type = type;
            this.x = WIDTH;

            if (type == 0) { // 仙人掌
                width = 40; height = 70; // 稍微加大了一点点仙人掌
                y = GROUND_Y - height;
            } else { // 飞鸟
                width = 60; height = 50;
                // 飞鸟高度调整，确保大恐龙站着会撞到，蹲下能躲过
                // 恐龙高150，蹲下高80。飞鸟放在离地 110 的位置
                y = GROUND_Y - 110 - height;
            }
        }

        void update(int speed) {
            x -= speed;
        }

        void draw(Graphics g) {
            if (type == 0) {
                if (imgCactus != null) g.drawImage(imgCactus, x, y, width, height, null);
                else { g.setColor(new Color(200, 50, 50)); g.fillRect(x, y, width, height); }
            } else {
                if (imgBird != null) g.drawImage(imgBird, x, y, width, height, null);
                else { g.setColor(Color.BLUE); g.fillRect(x, y, width, height); }
            }
        }

        Rectangle getBounds() {
            return new Rectangle(x + 5, y + 5, width - 10, height - 10);
        }
    }

    public static void main(String[] args) {
        JFrame frame = new JFrame("Big Dino Game");
        DinoGame game = new DinoGame();

        frame.add(game);
        frame.pack();
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }
}       