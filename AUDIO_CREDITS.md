# 音频来源与授权 / Audio Credits (v2.1.2)

`app/src/main/res/raw/` 中的氛围声说明如下。所有文件均经本项目用 ffmpeg 处理：裁切、交叉淡化成无缝循环、响度统一到约 -23 LUFS、编码为 Ogg Vorbis。

| 文件 | 内容 | 时长 | 来源 | 作者 | 授权 | 核实状态 |
|---|---|---|---|---|---|---|
| ambient_wheatfield.ogg | 风吹过高草 / 麦田 | 82.2 s | BigSoundBank #908 "Wind in Tall Grass" https://bigsoundbank.com/wind-in-tall-grass-s0908.html | Joseph SARDIN | CC0 1.0（站点授权页 https://bigsoundbank.com/licence.html 明确写明 CC0 / 公有领域，可商用、可修改、可再分发） | 已核实（页面） |
| ambient_fireplace.ogg | 壁炉木柴燃烧 | 27.3 s | Freesound "Fire.wav" https://freesound.org/people/PagDev/sounds/563305/ | PagDev（2021-03-13） | Creative Commons 0 | 页面已核实；与用户文件按标签、时长（约 29.3 s）匹配 |
| ambient_alpha_10hz.ogg | 180/190 Hz 双耳节拍（10 Hz） | 12 s | 本项目程序化合成 | 本项目 | CC0 1.0 | 自有 |
| alert_accessibility_lost.ogg | 掉线告警提示音 | 短 | 本项目程序化合成 | 本项目 | CC0 1.0 | 自有 |
| ambient_ocean.ogg | 海浪（小浪与沙滩） | 150.0 s（原 373.7 s，取 60 s 起 153 s，末 3 s 交叉淡入片头成环） | BigSoundBank #1448 "Small waves and beach #2" https://bigsoundbank.com/small-waves-and-beach-2-s1448.html | Joseph SARDIN | CC0（站点页脚标注 "Free, royalty-free sounds (CC0)"；授权页 https://bigsoundbank.com/licence.html） | 站点页面标注（候选搜索页保存）；未逐个重新打开单曲授权页 |
| ambient_rain.ogg | 雨声（轻雨） | 100.0 s（原 110.2 s，取 3 s 起 103 s） | Wikimedia Commons（候选文件名 wm7_light_rain_cc0.mp3） | kvgarlic（据 James 提供的信息） | 文件名含 cc0；具体授权页未在本机核实 | 未核实：本机没有保存 Wikimedia 页面，作者与授权请以原页面为准 |
| ambient_summer_night.ogg | 夏夜（夜间田野虫鸣） | 150.0 s（原 299.2 s，取 60 s 起 153 s） | BigSoundBank #1880 "Campaign at Night #4" https://bigsoundbank.com/campaign-at-night-4-s1880.html | Joseph SARDIN | CC0（站点页脚标注 "Free, royalty-free sounds (CC0)"；授权页 https://bigsoundbank.com/licence.html） | 同上 |
| ambient_forest.ogg | 森林（法国森林） | 150.0 s（原 273.4 s，取 60 s 起 153 s） | BigSoundBank #1440 "Forest, France #2" https://bigsoundbank.com/chene-fauteuil-from-senonches-france-s1440.html | Joseph SARDIN | CC0（站点页脚标注 "Free, royalty-free sounds (CC0)"；授权页 https://bigsoundbank.com/licence.html） | 同上 |
| ambient_mountain_stream.ogg | 山涧溪流 | 150.0 s（原 321.6 s，取 60 s 起 153 s） | BigSoundBank #2754 "Mountain stream #1" https://bigsoundbank.com/mountain-stream-1-s2754.html | Joseph SARDIN | CC0（站点页脚标注 "Free, royalty-free sounds (CC0)"；授权页 https://bigsoundbank.com/licence.html） | 同上 |
| ambient_light_rain.ogg | 小雨（帐篷内录制） | 150.0 s（原 209.5 s，取 40 s 起 153 s） | BigSoundBank #820 "Rain and thunder in a tent" https://bigsoundbank.com/rain-and-storm-in-a-tent-s0820.html | Joseph SARDIN | CC0（站点页脚标注 "Free, royalty-free sounds (CC0)"；授权页 https://bigsoundbank.com/licence.html） | 同上 |
| ambient_thunderstorm.ogg | 雷雨 | 150.0 s（原 158.0 s，取 2 s 起 153 s） | BigSoundBank #740 "Rain and Thunder #2" https://bigsoundbank.com/rain-and-storm-2-s0740.html | Joseph SARDIN | CC0（站点页脚标注 "Free, royalty-free sounds (CC0)"；授权页 https://bigsoundbank.com/licence.html） | 同上 |
| ambient_brown_noise.ogg | 棕噪音 | 57.0 s（原 60 s 合成 WAV） | 本项目程序化合成 | 本项目 | CC0 1.0 | 自有 |

v2.1.1 说明：海浪、雨声、夏夜、森林为替换旧音源（旧的用户提供 MP3 与 OpenGameArt 森林音已移除）；山涧溪流、小雨、雷雨、棕噪音为新增。上表 v2.1.1 新增/替换项的音源与选段均由 James（所有者）指定；音频文件由本项目重新处理：裁切为 57–150 s 的循环、末 3 s 等功率交叉淡入片头成无缝循环、响度约 -23 LUFS、Ogg Vorbis 96 kbps、44.1 kHz 立体声。

已核实的 CC0 项目无需署名，此处仍列出以示感谢。

---

# 冥想音乐来源 / Music Credits（供 v2.1.2 使用）

文件位于 app/src/main/res/raw/，文件名均以 music_ 开头。
所有曲目均经处理：截取片段、首尾 4 秒等功率交叉淡化成无缝循环、响度统一到约 -23 LUFS、编码为 Ogg Vorbis 96 kbps / 44.1 kHz 立体声。
授权：按使用者要求未逐一核实，下表「授权」栏记为「未核实」；如需公开分发请先自行确认授权。

| 中文名 | 文件 | 时长 | 原曲名 | 作者 | 来源页面 | 授权 |
|---|---|---|---|---|---|---|
| 暖流 | music_warm_drone.ogg | 144.0 s | Background Drones Vol 1 — rebel_base | Tsorthan Grove | https://opengameart.org/content/background-drones-vol-1 | 未核实 |
| 沉思 | music_contemplation.ogg | 114.0 s | Contemplation | Joth | https://opengameart.org/content/contemplation-0 | 未核实 |
| 荧光 | music_biolumina.ogg | 180.0 s | Biolumina | Tsorthan Grove | https://opengameart.org/content/biolumina | 未核实 |
| 薄光 | music_pale_window.ogg | 142.0 s | Background Drones Vol 1 — light_through_a_pale_window | Tsorthan Grove | https://opengameart.org/content/background-drones-vol-1 | 未核实 |
| 星殿 | music_galactic_temple.ogg | 165.0 s | Galactic Temple | yd | https://opengameart.org/content/galactic-temple | 未核实 |
| 深空 | music_out_there.ogg | 180.0 s | Space Music: Out There | yd | https://opengameart.org/content/space-music-out-there | 未核实 |

说明：「沉思」原曲只有约 120 秒，循环长度 114 秒，略短于 2 分钟。
解压：在项目根目录解压本包，文件会放到 app/src/main/res/raw/。
