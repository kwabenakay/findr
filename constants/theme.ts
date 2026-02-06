/**
 * Below are the colors that are used in the app. The colors are defined in the light and dark mode.
 * There are many other ways to style your app. For example, [Nativewind](https://www.nativewind.dev/), [Tamagui](https://tamagui.dev/), [unistyles](https://reactnativeunistyles.vercel.app), etc.
 */

import { Platform } from "react-native";

const tintColorLight = "#6C5CE7";
const tintColorDark = "#B5A9FF";

export const Colors = {
  light: {
    text: "#0C1017",
    background: "#F5F7FB",
    surface: "#FFFFFF",
    surfaceElevated: "#F0F3FA",
    border: "#E1E6EF",
    subtleText: "#566172",
    tint: tintColorLight,
    success: "#1F9D6A",
    warning: "#E08B3D",
    danger: "#E5484D",
    gradientStart: "#6C5CE7",
    gradientEnd: "#5AA0FF",
    icon: "#7A8798",
    tabIconDefault: "#7A8798",
    tabIconSelected: tintColorLight,
  },
  dark: {
    text: "#E8ECF1",
    background: "#0C0F14",
    surface: "#151A23",
    surfaceElevated: "#1B2230",
    border: "#232B3B",
    subtleText: "#9AA6B2",
    tint: tintColorDark,
    success: "#2BD18C",
    warning: "#F0A35A",
    danger: "#FF6B6B",
    gradientStart: "#8B7CFF",
    gradientEnd: "#6DB0FF",
    icon: "#96A1AE",
    tabIconDefault: "#96A1AE",
    tabIconSelected: tintColorDark,
  },
};

export const Fonts = Platform.select({
  ios: {
    /** iOS `UIFontDescriptorSystemDesignDefault` */
    sans: "system-ui",
    /** iOS `UIFontDescriptorSystemDesignSerif` */
    serif: "ui-serif",
    /** iOS `UIFontDescriptorSystemDesignRounded` */
    rounded: "ui-rounded",
    /** iOS `UIFontDescriptorSystemDesignMonospaced` */
    mono: "ui-monospace",
  },
  default: {
    sans: "normal",
    serif: "serif",
    rounded: "normal",
    mono: "monospace",
  },
  web: {
    sans: "system-ui, -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif",
    serif: "Georgia, 'Times New Roman', serif",
    rounded:
      "'SF Pro Rounded', 'Hiragino Maru Gothic ProN', Meiryo, 'MS PGothic', sans-serif",
    mono: "SFMono-Regular, Menlo, Monaco, Consolas, 'Liberation Mono', 'Courier New', monospace",
  },
});
