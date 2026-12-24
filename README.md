# OpenPhysicsControl

[![Build](https://github.com/twme-ai/OpenPhysicsControl/actions/workflows/build.yml/badge.svg)](https://github.com/twme-ai/OpenPhysicsControl/actions/workflows/build.yml)

OpenPhysicsControl 是從零撰寫、採 MIT 授權的 Bukkit 世界物理控制插件。它不編譯、打包或引用 Dymeth/PhysicsControl 的原始碼；該專案僅作為資料遷移相容目標與選單資訊架構參考。

## 平台

- Paper 26.3 / Java 25（以 `26.3.build.235-stable` 編譯，並在 Paper 26.3 build 235 以 Mineflayer 黑箱測試驗證）
- Spigot 26.3 / Java 25（以 `26.3-R0.1-SNAPSHOT` 編譯驗證）
- Folia：所有物理處理只存取事件所在 region，不建立全域排程工作，也不跨 region 操作玩家或實體；已在 Folia 26.3 build 6（alpha）完成載入、指令、重新載入及乾淨停用驗證
- `plugin.yml` 維持 `api-version: '1.13'`

## 功能

89 項規則可按世界獨立控制，涵蓋方塊與流體、火焰與氣候、植物生長、實體物理、玩家互動、紅石以及自動化方塊。實驗性情境控制可停止玩家右鍵方塊、玩家操作或乘坐實體、展示框、畫與 26.3 坐墊脫落、床與重生錨的方塊來源爆炸、新放置方塊的初始連接，並以單一規則控制嗅探獸蛋完整孵化。預設值位於 `plugins/OpenPhysicsControl/default-rules.yml`，各世界狀態儲存在 `plugins/OpenPhysicsControl/worlds/<世界名稱>.yml`。設計與設定範例見 [`docs/scenario-controls.md`](docs/scenario-controls.md)，完整事件來源及測試狀態見 [`docs/physics-matrix.md`](docs/physics-matrix.md)。

`/opc` 開啟三列固定位置的物理分類選單，選擇分類後才會顯示該組規則；分類布局延續舊版熟悉的互動、建造、重力與流體、世界、生長區域，並加入機械分類。亦可使用 `/openphysics`、`/ophysics` 或 `/pc`。其他指令：

```text
/opc on|off|toggle [world]
/opc set <rule> <on|off|toggle> [world]
/opc set <rule> <on|off> *
/opc material <rule> <material> <on|off|toggle|clear> [world]
/opc entity <rule> <entity> <on|off|toggle|clear> [world]
/opc language [auto|en|zh_tw]
/opc debug [on|off|<rule>]
/opc reload
```

### 一鍵開關整個世界

`/opc off` 停止目前所在世界的所有物理規則，`/opc on` 全部恢復，`/opc toggle` 切換；加上世界名稱可指定其他世界，控制台必須指定世界。回覆附有反向按鈕，可以直接點回來。

```text
/opc off
/opc toggle world_nether
```

- `toggle` 的判斷：只要有任何一條規則處於停止狀態就全部恢復，全部運作中才會全部停止。
- 這會**改寫每條規則的值**，因此先前個別關閉的規則在 `on` 之後也會變成運作中，不會自動還原。
- 不受影響：玩家互動（`player-block-interactions`、`player-entity-interactions`）、`natural-regen`、選用的 `block-hit-projectile-removal`，以及方塊與實體覆寫。
- 涵蓋範圍與下述 Axiom「凍結更新」勾選框相同，兩者會同步。權限與 `/opc set` 相同。

### 一次修改所有世界

`/opc set <rule> <on|off> *` 以 `*` 代替世界名稱，會同時寫入：所有已載入世界、`worlds/` 內尚未載入世界的存檔，以及 `default-rules.yml`（讓之後新建的世界也採用相同值）。各世界目前狀態可能不同，因此 `*` 只接受 `on` 或 `off`，不接受 `toggle`。需要 OP 或 `openphysicscontrol.set`；只有 `openphysicscontrol.set.current-world` 不足以使用 `*`。

```text
/opc set hanging-entity-detachment on *
```

### Axiom 凍結更新（No Updates）

安裝 [AxiomPaper](https://modrinth.com/plugin/axiom-paper-plugin) 時，Axiom 編輯器的 **World Properties** 視窗會多出「OpenPhysicsControl」分類與「凍結更新」勾選框。它是該世界所有物理規則的總開關：勾選會停止所有可凍結的物理規則（世界檔各規則寫為 `false`）；取消會關閉所有物理限制選項，讓這些規則全部恢復運作（寫回 `true`）。玩家互動（`player-block-interactions`、`player-entity-interactions`）、`natural-regen` 與選用的 `block-hit-projectile-removal` 不在此開關內，方塊材質與實體覆寫也會保留。任何可凍結規則處於停止狀態時勾選框會顯示為勾選；取消勾選即一次關閉全部物理限制。

勾選框與 `/opc on|off|toggle`、`/opc set <rule> on|off`（任一可凍結規則）、`/opc set <rule> ... *`、`/opc` 選單、`/opc reload` 及世界檔雙向同步。Axiom 端需要 AxiomPaper 的 world property 權限（`axiom.world.property`），OpenPhysicsControl 另外檢查上述修改權限；沒有權限的人勾選會被拒絕，勾選框也會還原。勾選框與分類名稱使用伺服器預設語言（`config.yml` 的 `default-language`）。未安裝 AxiomPaper（或在 Spigot 上）時，插件照常運作，只是沒有這個勾選框；AxiomPaper 為選用依賴，建置時以簽章 stub 編譯，`verifyNoAxiom` 會確保 stub 不會被打包進插件 JAR。

### 除錯：找出是哪條規則擋住了動作

`/opc debug` 開啟後，插件每阻擋一個事件，就會即時傳一則訊息給開啟者（玩家或控制台），列出規則名稱與鍵值、事件類別、世界、座標、對象，以及可取得的原因（`cause=`）與觸發者（`by=`）。例如：

```text
[OpenPhysicsControl] 已阻擋 展示框、畫與坐墊脫落 (hanging-entity-detachment)｜EntityBreakByEntityEvent｜world 10 101 -4｜cushion cause=ENTITY by=player:Steve
```

玩家看到的每則訊息下方會附上可點擊的按鈕，直接在事件發生的世界放行：

```text
  點擊放行： [整條規則] [方塊 grass_block] [實體 enderman]
```

- **整條規則**：等同 `/opc set <rule> on <world>`。
- **方塊**：只放行這種方塊，等同 `/opc material <rule> <material> on <world>`。
- **實體**：只放行這種實體，等同 `/opc entity <rule> <entity> on <world>`。

只會列出點了真的有效的按鈕：若動作是被方塊或實體覆寫擋住，訊息會標示 `override=<名稱>`，並只提供該覆寫的按鈕。點擊後的回覆附有 **[停止]**／**[恢復]** 與 **[清除覆寫]**，可以立即改回來；直接輸入上述指令也會有相同按鈕。滑鼠移到按鈕上可預覽要執行的指令。按鈕只提供給有權修改該世界的玩家，控制台則只顯示文字。

- `/opc debug`：切換追蹤全部規則。
- `/opc debug <rule>`：只追蹤一條規則，並顯示該規則在目前世界的狀態。
- `/opc debug off`：關閉。玩家離線時也會自動關閉。

相同規則與事件每秒最多顯示一則，其餘以「另有 N 次相同事件未顯示」合併，避免方塊更新等高頻事件洗版。沒有人開啟追蹤時幾乎不增加負擔。需要 OP 或 `openphysicscontrol.debug`。

### 權限

- `openphysicscontrol.menu`：開啟玩家當下世界的物理規則選單。
- `openphysicscontrol.set`：透過指令或選單修改任何已載入世界。
- `openphysicscontrol.set.current-world`：只允許玩家透過指令或選單修改當下所在世界；即使在指令中指定其他世界，或開啟選單後移動到其他世界，也不會放行。
- `openphysicscontrol.reload`：重新載入設定與世界規則。
- `openphysicscontrol.debug`：使用 `/opc debug` 追蹤被阻擋的事件（預設 OP）。

OP 仍可修改所有世界。若玩家同時擁有 `openphysicscontrol.set` 與 `openphysicscontrol.set.current-world`，範圍較大的 `openphysicscontrol.set` 優先。

指令狀態以規則行為為準：大多數規則的 `on` 代表物理正常運作、`off` 代表停止；`block-hit-projectile-removal` 則是相容舊版的可選清理，`on` 時會移除命中方塊的箭矢與三叉戟，預設 `off` 以保留原版箭矢留存。

`entity-collisions` 使用 Paper 26.3 新增的 `EntityCollideWithEntityEvent`，`off` 會讓生物、玩家等實體不再被彼此推開；Spigot 沒有對應事件，該規則在 Spigot 上不生效並於啟動時記錄警告。客戶端仍可能自行預測玩家推擠，需搭配隊伍碰撞規則才能完全消除畫面上的推擠。`mob-construction` 控制以方塊結構建造雪人、鐵魔像、銅魔像與凋零怪；`off` 時結構方塊會保留，不會生成生物。`trial-vaults` 控制試煉寶庫：`off` 時插入試煉鑰匙會被拒絕且鑰匙不會被消耗，展示物品停止輪替；在 Paper 上，未啟動的寶庫也不會因玩家靠近而啟動。已在開啟或吐出獎勵途中的寶庫會完成該次流程，避免鑰匙被吞掉。

`vertical-plant-growth` `off` 時，除了不再長高外，甘蔗與仙人掌由隨機刻累加的 age 也會停在原值；指令直接設定 age 不受影響。

`oxygen-depletion` 的 `off` 只會阻止水中氧氣減少，離水後仍會恢復氧氣；`drowning-damage` 是獨立規則。`fire-damage` 不會攔截仙人掌、甜莓叢或尖滴水石等一般接觸傷害，這些不屬於火焰與高溫控制範圍。

`default-rules.yml` 會在首次啟動時產生，並列出全部規則；除上述清理選項外，`true` 代表物理運作，`false` 代表停止。世界檔已有的值優先，只有新世界或世界檔缺少的規則才採用預設值。從舊版升級時，插件會在同名世界檔尚不存在的前提下，自動將 `<world-uuid>.yml` 搬移為 `<世界名稱>.yml`，不會覆寫既有名稱檔。世界名稱中的路徑或系統保留字元會以百分比編碼。

### 依方塊材質細化

每個規則仍保有原本的一鍵 `true`/`false` 基準值，也可用精確 Bukkit `Material` 名稱覆寫特定方塊。世界檔的 `material-overrides` 優先於 `default-rules.yml`；`on` 代表該材質的物理運作，`off` 代表停止，`clear` 則移除世界覆寫並回到預設或基準值。

```yaml
# worlds/survival.yml
gravity: false
crop-growth: true
explosion-block-damage: false

material-overrides:
  gravity:
    SAND: true
    RED_SAND: true
  crop-growth:
    WHEAT: false
  explosion-block-damage:
    WHITE_WOOL: true
```

上述範例會停止所有掉落方塊，僅保留沙與紅沙；停止小麥生長但保留其他作物；停止爆炸破壞方塊但仍允許破壞白色羊毛。一般方塊事件會以變化前的方塊為準。活塞則檢查所有被移動的方塊，任何被停止的材質都會取消整次推動；爆炸則逐一從受影響清單保護被停止的材質。天氣、生怪、氧氣與純實體事件沒有方塊主體，仍只採用規則的一鍵基準值。

`player-block-interactions` 也支援方塊材質覆寫，因此可以維持整體玩家互動開啟，只針對 `RESPAWN_ANCHOR`、床、鐵砧、雕紋書櫃等指定方塊停止右鍵操作。

### 依實體類型細化

以實體為主體的規則可用精確 Bukkit `EntityType` 名稱（例如 `CREEPER`、`ENDERMAN`、`ITEM_FRAME`、`PLAYER`）覆寫，格式與方塊材質覆寫相同，寫在 `entity-overrides`：

```yaml
mob-griefing: true
explosion-block-damage: false

entity-overrides:
  mob-griefing:
    ENDERMAN: false
  explosion-block-damage:
    TNT: true
```

上述範例只禁止終界使者搬動方塊，並且只讓 TNT 的爆炸破壞方塊。

同時有方塊與實體覆寫時：任一覆寫為 `off` 就停止；否則任一覆寫為 `on` 就放行；都沒有才採用規則本身的值。因此可以放行 TNT，同時用方塊覆寫保護箱子。

比對的是規則作用的實體：受傷、著火、生成或轉化的生物，破壞或踩踏方塊的生物，爆炸的實體，發射的投射物，脫落的展示框或畫，以及玩家右鍵或乘坐的對象。純方塊事件、天氣、`item-despawn`、`item-merge`、`hunger`、`natural-regen`，以及同時涉及兩個實體的 `entity-collisions` 不套用實體覆寫。

## GitHub Actions

`.github/workflows/build.yml` 會在 push、pull request 與手動觸發時使用 Java 25，先驗證 Spigot 26.3 profile，再建立 Paper 26.3 shaded JAR，並將 `OpenPhysicsControl.jar` 上傳為 workflow artifact。

## 從 Dymeth PhysicsControl 遷移

保留 `plugins/PhysicsControl` 資料目錄、移除舊 JAR 並安裝 OpenPhysicsControl 後，插件會在每個世界首次載入時自動匯入舊版設定。來源檔會保留，既有 OpenPhysicsControl 世界檔不會被覆寫。完整的資料位置、規則對照、聚合規則的保守 `false` 優先策略與無對應選項見 [`docs/migration-from-dymeth-physicscontrol.md`](docs/migration-from-dymeth-physicscontrol.md)。

紅樹林胎生苗分成三種行為：

- 種在地面後自然長成紅樹，由 `tree-growth`（GUI「樹木生長」）控制。
- 使用骨粉催生時，`bone-meal` 可以直接停止；若骨粉已允許，長成樹仍同時受 `tree-growth` 控制。
- 懸掛在紅樹林樹葉下方的胎生苗由 age 0 自然成熟至 age 4，同樣由 `tree-growth` 控制；`off` 會將每次自然成熟安全回復至原 age。指令直接設定 age 不受影響，骨粉催熟仍由 `bone-meal` 控制。

玩家未指定語言時會依 Minecraft client locale 選擇英文或繁體中文，偏好持久化在 `player-languages.yml`。訊息檔位於 `lang/*.yml` 並使用 MiniMessage 格式。

## 依賴與建置

唯一打包的 runtime 是 MiniMessage 及其必要 Adventure 元件；所有類別 relocation 到插件內部 namespace。Bukkit/Paper API 為 `compileOnly`。

```bash
# 在本目錄執行，預設 Paper 26.3 API
JAVA_HOME=/path/to/jdk-25 ./gradlew clean build

# Spigot 26.3 API 相容性建置
JAVA_HOME=/path/to/jdk-25 ./gradlew clean build -PserverPlatform=spigot
```

產物：`build/libs/OpenPhysicsControl.jar`

## 測試

```bash
# 分類、語系完整性與 descriptor 測試
JAVA_HOME=/path/to/jdk-25 ./gradlew clean test

# Mineflayer 黑箱測試；預設下載已鎖定雜湊值的 Paper 26.3 build 235 與 ViaVersion/ViaBackwards 5.12.2
JAVA_HOME=/path/to/jdk-25 ./gradlew shadowJar testDriverJar
cd tests/mineflayer
npm ci
JAVA_HOME=/path/to/jdk-25 npm test

# 其他目標：26.1.2（Mineflayer 直連）或 1.21.11
OPC_TEST_TARGET=26.1.2 JAVA_HOME=/path/to/jdk-25 npm test
# 只跑部分案例
OPC_TEST_ONLY=testGravity,testPistons JAVA_HOME=/path/to/jdk-25 npm test
```

Mineflayer 4.39.0 最高支援 Minecraft 26.1，因此 26.3 目標以 ViaVersion/ViaBackwards 把 26.1 客戶端橋接到 26.3 伺服器。橋接後客戶端的移動封包會被伺服器判定無效，ViaBackwards 也會丟棄「對方塊使用」封包，所以 26.3 目標只以指令移動機器人，方塊右鍵改由僅供測試的 `OpenPhysicsControlTestDriver.jar`（`src/testDriver`，不會打包進插件）在伺服器端呼叫與封包處理相同的原版 `useItemOn` 路徑。直連的 26.1.2 目標仍以真實封包驗證同一組互動。

## 授權

本目錄的程式碼採 [MIT License](LICENSE)。它不包含根目錄相容性分支或原始 Dymeth/PhysicsControl 專案的程式碼。
