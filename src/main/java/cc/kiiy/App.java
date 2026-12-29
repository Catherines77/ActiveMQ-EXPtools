package cc.kiiy;

import cc.kiiy.ui.MainFrame;
import com.formdev.flatlaf.themes.FlatMacDarkLaf;

import javax.swing.*;

public class App {
    
    public static void main(String[] args) {
        // FlatLaf 的 Windows 原生窗口边框（FlatWindowsNativeWindowBorder，走本地库）在 Java 8 上会
        // 和 AWT-Windows 线程争抢 AWTTreeLock 造成死锁：
        //   EDT 在 JTabbedPane.setSelectedIndex → Component.hide → updateCursorImmediately
        //        → WGlobalCursorManager.findHeavyweightUnderCursor(native) 持锁不返回；
        //   AWT-Windows 线程在 FlatWindowsNativeWindowBorder$WndProc.onNcHitTest → getGraphicsConfiguration 等这把锁；
        // 两边互等 → 界面不再处理任何消息（表现为"无响应"）。
        // Java 8 上默认关掉原生库规避；确实想要原生标题栏可以显式加 -Dflatlaf.useNativeLibrary=true 打开。
        if (System.getProperty("flatlaf.useNativeLibrary") == null
                && "1.8".equals(System.getProperty("java.specification.version"))) {
            System.setProperty("flatlaf.useNativeLibrary", "false");
        }

        try {
            FlatMacDarkLaf.setup();
        } catch (Exception e) {
            e.printStackTrace();
        }
        
        SwingUtilities.invokeLater(() -> {
            MainFrame mainFrame = new MainFrame();
            mainFrame.setVisible(true);
        });
    }
}
