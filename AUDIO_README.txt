ZenSpaceFocus v2.1.3 源码包（含 6 套主题背景图，不含音频文件）

本包已内置 6 套主题对应的山谷背景图（app/src/main/res/drawable-nodpi/*.webp），不包含 app/src/main/res/raw/ 下的音频文件。
编译前，请在项目根目录（本文件所在目录）依次解压以下三个音频包：
  1. ZenSpaceFocus-v2.1.1-audio-1.zip（自然声包 1 + 告警音）
  2. ZenSpaceFocus-v2.1.1-audio-2.zip（自然声包 2）
  3. ZenSpaceFocus-v2.1.2-music.zip（冥想音乐包，music_*.ogg）

解压完成后，执行：
  ./gradlew assembleDebug

音频来源与授权详见 AUDIO_CREDITS.md（应用内「设置 → 关于 → 音频来源与授权」也可直接查看）。
