# AutoCanvas

**Android Auto 的獨立虛擬螢幕與觸控實驗** · Android 14+ · Root · Java 17

在手機選一個 App，AutoCanvas 會在 Android Auto 連線時把它移到專用虛擬螢幕，將畫面傳到車機。手機仍可顯示自己的桌面。車機主畫面支援點按、滑動、雙指縮放和返回。右側媒體封面及桌面小工具僅提供預覽。

> 僅在安全停車時設定和操作。這是個人側載實驗，使用 Android Auto 車用範本，未經 Google Play 車用審核。車機可能拒絕顯示、限制手勢或覆蓋部分畫面。請勿在駕駛時操作手機 App。

## 快速開始

1. 安裝自行簽署的 AutoCanvas，開啟「無障礙設定」並啟用 AutoCanvas。服務在背景監聽 Android Auto 連線，未要求讀取視窗內容。
2. 點「選擇其他 App」，搜尋手機上的應用程式。預設是神盾，未安裝時請先選其他 App。
3. 選擇「加入車機常用」可固定最多六個 App。在停車時從車機「常用」切換。切換時舊 App 會先嘗試回到手機，過程可能需要數秒。
4. 需要觸控時，請為該 App 開啟「允許車機觸控」。各 App 的觸控開關預設關閉。「分享到媒體封面與小工具」也按 App 分開設定，只有神盾預設開啟。
5. 連接 Android Auto，依 Root 管理器的提示授權 AutoCanvas。選擇車機上的 AutoCanvas。部分主機會要求先進入平移模式才能使用手勢。
6. 停止使用時，關閉「連車時啟用虛擬螢幕」或中斷車機連線。虛擬螢幕會釋放，返回手機的 App 可能仍在執行。

## 手勢與畫面

| 操作 | 處理方式 |
| --- | --- |
| 點按 | 依車機可見範圍、縮放與黑邊換算座標，忽略畫面外的點 |
| 滑動與甩動 | 主機只提供位移與速度。助手合併短時間內的事件，以畫面中心為基準重建滑動。無法精確拖曳指定把手 |
| 縮放 | 將焦點和倍率重建成兩指手勢。主機沒有提供焦點時使用中央 |
| 上一步 | 對虛擬螢幕送出 Android 返回鍵。需要開啟觸控 |
| 分割畫面 | 可見區域穩定 1.2 秒後重新調整虛擬螢幕和影像緩衝區。過渡時先等比縮放 |
| 小工具與媒體 | 使用同一畫面的縮圖。主機決定更新頻率，切換音樂可能取代預覽 |

Android Auto 的 [SurfaceCallback](https://developer.android.com/reference/androidx/car/app/SurfaceCallback) 只提供部分手勢。有些車機不會呼叫點按或縮放。沒有原始的手指按下與抬起事件，因此本版沒有精確長按、多指自由拖曳或旋鈕游標。範本與繪圖限制見 [Android for Cars](https://developer.android.com/training/cars/apps/library/draw-maps)。

## 實測與限制

- 已在 Android 16 的 Samsung 手機上，以真實的 Root 虛擬螢幕與獨立測試 App 驗證。車機手勢由測試程式模擬，未以實體車機驗證本版。
- 亮屏時，764 × 620 橫向和 404 × 680 直向都收到點按、滑動、雙指手勢和返回鍵。手勢送往虛擬螢幕，未送往手機預設螢幕。
- 熄屏時仍能取得影像。測試機進入 Doze 後只收到返回鍵，點按、滑動和縮放未送達。若要使用觸控，請在停車時保持手機亮屏。
- 使用私有平台 API，Android 版本和廠牌可能影響相容性。虛擬螢幕不轉送手機桌面，不處理系統權限視窗、其他套件的活動或受保護內容。某些 App 會拒絕在次要螢幕執行或在尺寸改變時重啟。
- 串流使用 JPEG 與本機管線，設定的取樣上限約為每秒 13 張。適合儀表與簡單操作。聲音仍由原 App 和系統路由，AutoCanvas 只播報連線狀態。

## 安全與隱私

Root 授權適用於整個 APK。請先檢查程式碼、自行建置並只在可信任的裝置上使用。不要投影密碼管理、付款、驗證器或私人通訊 App。允許觸控就代表車內其他人也可能操作已選的 App。不要把手機鎖屏當成車機的權限保護。

助手不申請網路或定位權限。畫面留在記憶體與本機管線，系統、車機和媒體服務可能快取縮圖。只在選取套件位於專用顯示器最上層時送圖和輸入。此檢查無法逐像素辨識其他覆蓋層。切換應用程式、調整解析度及重建螢幕時可能短暫停圖。

## 建置

使用 JDK 21、Android SDK Platform 36、Build Tools 36 和隨附的 Gradle Wrapper。Java 原始碼相容級別為 17。設定 `ANDROID_HOME` 後執行

```sh
./gradlew testDebugUnitTest assembleRelease
```

Windows 使用 `gradlew.bat`。預設 release 未簽章，輸出在 `build/outputs/apk/release/`。請用自己保管的金鑰簽署，勿將金鑰加入版本控制。僅為相容舊的本機測試安裝，`-PlocalUpgrade` 可選用開發機既有的 debug 金鑰簽署不可偵錯的 release。公開發行請使用專屬的正式簽章。

為了原地更新神盾助手，保留應用程式 ID `tw.local.aegisaa` 及原有的無障礙元件名稱。若簽章不同，無法直接覆蓋安裝。卸載前先停用投影、撤銷 Root 和無障礙權限。

## 維護與架構

| 元件 | 負責工作 |
| --- | --- |
| Main、Apps | 搜尋啟動器、常用清單及各 App 的觸控與分享偏好 |
| Reader、Viewport | 連線狀態、子程序、影像、動態尺寸 |
| Projector | 透過 su 啟動的子程序，建立私有虛擬螢幕、擷取影像、釋放資源 |
| Car、Mapping、Touch | 車機繪製、座標換算、手勢重建及輸入目的地檢查 |
| Widget、Voice、Art | 選用的預覽與狀態播報 |

`main` 是唯一持續開發的分支。[aegis-only](https://github.com/Andy312432/AutoCanvas/tree/aegis-only) 保存 v0.7 的神盾專用版本。神盾的自動恢復邏輯仍保留在通用版，其他 App 不會被反覆強制重開。

[問題回報](https://github.com/Andy312432/AutoCanvas/issues) 請附 Android、Android Auto、Root 管理器版本、車機尺寸及手機亮滅狀態。分享記錄前請移除個人資訊。

## 與 AnyAuto 的差異

[AnyAuto](https://github.com/GitMag/AnyAuto) 使用 Shizuku、OpenGL 與虛擬螢幕，也支援旋鈕及觸控板。本專案沿用神盾助手的直接 Root 架構，不需要 Shizuku、LSPosed 或開機模組。選擇 Root 是為了沿用原本的連線與恢復流程。它不會增加主機回傳的手勢種類，也不保證更高的畫面更新率。
