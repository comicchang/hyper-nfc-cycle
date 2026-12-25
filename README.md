> [!NOTE]
> 本项目已合并至统一 HyperOS 轻量增强模块 **[HyperTweaks](https://github.com/comicchang/hyper-tweaks)**（单 APK 集成 CarWith 投屏解锁、全局搜索增强与 NFC 门禁轮询，按需勾选作用域即可独立生效）。后续新功能与维护均在 `hyper-tweaks` 进行，请勿与本旧模块同时启用以免重复 Hook。

<div align="center">

<img src="docs/assets/icon.svg" width="84" height="84" alt="HyperNfcCycle Icon" />

# hyper-nfc-cycle（NFC 门禁多卡轮询）

**小米 HyperOS 门禁卡刷卡自动按序轮询——仅限门禁卡，支持 2 张、3 张或更多门禁卡循环切换，息屏也稳**

**简体中文** | [English](README.en.md)

[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-blue.svg)](LICENSE)
[![Scope: NFC + MiPay](https://img.shields.io/badge/Scope-com.android.nfc%20%2B%20tsmclient-blue.svg)](#三步上手)
[![Java 11](https://img.shields.io/badge/Java-11-orange.svg)](build.sh)
[![Offline CI](https://img.shields.io/badge/CI-Java%20%2B%20Hygiene-brightgreen.svg)](.github/workflows/ci.yml)

[解决什么问题](#解决什么问题) · [三步上手](#三步上手) · [原理与安全边界](#工作原理) · [常见问题](#常见问题-faq) · [离线构建](#离线验证与构建)

</div>

---

## 解决什么问题

日常进出园区、办公楼、考勤机、小区单元门时，经常需要连续刷 2 张甚至 3–4 张不同的门禁 IC 卡。小米钱包默认停在当前卡不动，每次都要亮屏解锁、滑卡再刷。

**hyper-nfc-cycle**（原 `NfcCardToggle`，包名保持 `com.ooxxcc.nfctoggle` 不变）把多张门禁卡变成顺滑的循环队列：

- **支持多卡按序循环**：不限于 2 张卡，可以把 2 张、3 张或更多门禁卡排成 `#1 → #2 → #3 → #1` 的固定顺序，随时用 `↑ / ↓` 调序。
- **严格仅限门禁卡**：只读取和切换 MIFARE 门禁卡，从底层与界面双重排除公交卡、银行卡、车钥匙、eID；未选进轮询队列的其他门禁卡也绝不触碰。
- **场内锁定不打断刷卡**：接触读卡器期间始终持续读取当前同一张卡，不在场内切卡；脉冲型读卡器的短瞬掉场或手部微抖（在离场确认窗口内恢复 RF）自动合并为同一次接触。
- **显式拿开才切下一张**：只有将手机显式拿开并连续无场超过确认时长（默认 `650 ms` + 系统原生 `150 ms` ≈ `0.8 秒`）后，才轻震切到下一张卡，再次放回即直接读取新卡。
- **息屏连刷依然稳**：覆盖息屏 CPU 休眠和小米钱包进程冻结问题，拿开后后台可靠完成切换。

## 工作原理

<p align="center">
  <img src="docs/assets/architecture-overview.svg" alt="hyper-nfc-cycle 架构图" width="100%" />
</p>

## 三步上手

1. **安装并勾选作用域**：安装 `NfcCardToggle.apk`，在 Vector / LSPosed 管理器中启用「NFC门禁轮询」，作用域**同时勾选两个进程**：
   - `com.android.nfc`（NFC 服务）
   - `com.miui.tsmclient`（小米钱包 / 智能卡服务）
   勾选后**重启手机**一次确保双进程生效。
2. **勾选门禁卡并排好顺序**：打开「NFC门禁轮询」，在门禁卡列表里点击加入 2 张或更多门禁卡，用每行右侧的 `↑ / ↓` 排成你进门的真实刷卡顺序，点 **「保存并立即生效」**（支持自动兼容迁移旧版 A/B 双卡配置）。
3. **测试一下**：点 **「手动切下一张测试」** 验证循环顺序是否正确；底部日志区会实时记录 `CYCLE / HOLD / SKIP` 事件（附接触跨度与脉冲次数），方便实地微调离场确认时长和冷却时间。

## 常见问题 FAQ

**会影响刷地铁公交卡或银联卡吗？**
绝对不会。模块只从门禁卡集合读取候选卡，且刷卡离场时只有「当前激活卡正好在你勾选的门禁轮询队列里」才会切换；公交卡、银行卡或未勾选的门禁卡一律记录 `SKIP` 不做任何操作。

**工卡贴在读卡器上时中途自己切卡，或者拿开后切卡太慢怎么调？**
- 离场确认（默认 `650 ms`，叠加系统原生 `150 ms` 共约 `800 ms`）：脉冲周期特别慢的读卡器可调大到 `900–1500 ms`；想拿开更快切卡可调小到 `350–500 ms`。
- 切卡冷却（默认 `900 ms`）：极端射频干扰导致连跳两张卡时可调大到 `1200–1500 ms`。

## 目录结构

| 路径 | 用途 |
|---|---|
| `src/com/ooxxcc/nfctoggle/CardRingRouter.java` | 纯 Java 门禁卡类型校验、N 卡循环路由与接触会话状态机（零 Android 依赖，可 JVM 直测） |
| `src/com/ooxxcc/nfctoggle/MainHook.java` | 双进程 Hook（`com.android.nfc` 唤醒与防重放 RF 事件 + `com.miui.tsmclient` 场内锁定与显式离场切卡） |
| `src/com/ooxxcc/nfctoggle/ConfigActivity.java` | 配置界面（门禁卡多选、↑/↓ 排序、循环顺序预览、参数调节与日志面板） |
| `tests/CardRingRouterTest.java` | 门禁卡过滤、循环路由与接触状态机单元测试（13 组） |
| `tests/test_repo_hygiene.py` | 脱敏、二进制白名单与 `inject_dex.py` 自动化门禁 |

## 离线验证与构建

```bash
# 1. 运行 Java 路由与状态机单测（13 组）+ Python 脱敏与卫生门禁
make check

# 2. 本地构建 APK
mkdir -p .envs/config && cp .env.example .envs/config/build.env
chmod 600 .envs/config/build.env
ALLOW_NEW_KEYSTORE=1 ./build.sh
```

## 开源协议与免责声明

本项目采用 [Apache-2.0](LICENSE) 开源协议，详见 [NOTICE](NOTICE)。不分发任何 OEM 专有 APK、门禁卡密钥或用户数据。
