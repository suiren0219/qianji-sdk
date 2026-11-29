# Qianji SDK（本地研究）

**作者：[suiren0219](https://github.com/suiren0219)**

本项目从钱迹 v4.5.5 的反编译研究材料中筛选、核验并规范化少量数据语义，提供可作为 Gradle 依赖的 Kotlin/JVM 核心库和 Kotlin 实现的 Android AAR，保留公开的 Java 调用方式。它不是钱迹官方 SDK，不包含原 App 的界面、服务、网络客户端、登录状态、存储凭据或资源文件。

> **仅供学习、互操作与本地研究。** 上游应用、反编译材料和第三方依赖的使用仍受各自许可与适用法律约束。不得将本研究产物用于未授权访问、冒充发送方、绕过付费功能或分发受限内容。

## 来源与选型

- `base-re/out_java/sources` 提供 jadx Java，适合阅读字段和业务逻辑，但抽样发现部分方法以 `Method not decompiled` 占位，不能将其视作完整可执行实现。
- `qianji-reborn/app/libs` 中的 dex-to-jar 保存了更完整的业务字节码，适合用来交叉确认字段、类型、时间单位和查询语义；其 jar 也混有 UI、资源、第三方及大量混淆业务代码，不适合整体打包。
- SDK 因而采用：用 jadx 源码理解、用原始 jar 字节码核对，在 `com.qianji.sdk` 下独立重建所需 DTO、纯 Kotlin/JVM 规则和 Android 适配。不复制整套原始类、不复用原包名 Parcelable，也不搬入原应用的全局单例或 DAO 闭包。生产源码分别位于 `src/main/kotlin/` 与 `android-library/src/main/kotlin/`；Java 测试和 consumer smoke 用于验证 Java 互操作。

本次只读侦察的依据：

- jadx 共 15,110 个 Java 文件，钱迹业务目录有 550 个文件；明确的未实现方法出现在 `R.java:12447`、`CalculatorView.java:209`、`BillXlsxExportor.java:266`、`OcrShareActivity.java:1183`。另有 `BookDao.readEntity` 构造函数恢复失败及预算辅助方法类型推断异常，因此没有直接编译整份反编译输出。
- `classes.jar`、`classes2.jar` 不包含 `com/mutangtech/qianji/` 类；对应 `full-classes.jar`、`full-classes2.jar` 才保留这些业务类。用两份完整版加 `classes3.jar`–`classes5.jar` 核对，总计 35,430 个类。
- 对 Book/Category/Bill/Budget 整类及 DAO 的静态保守引用闭包约为 17,569 类，涉及 MMKV、UI 和网络；它不是运行时必加载数量，但足以说明整类搬入会破坏小型 SDK 的依赖边界。
- 四表字段参考原 `BookDao.java:53`、`CategoryDao.java:46`、`BillDao.java:85`、`BudgetDao.java:43`。原 `DaoMaster` 字节码 schema 为 128；reader 以所需表和列判断兼容性，原样报告实际文件版本。

`tools/inventory_inputs.py` 可在持有相应本地研究材料时重新生成源文件数量、jar SHA-256 和类别清单，输出在 `build/verification/input-inventory.json`。上述路径均相对于原研究工作区，相关反编译材料不随此独立仓库上传，也不是 SDK 编译或测试的依赖。各 API 的 KDoc 保留了具体方法来源及语义差异，sources JAR 继续发布；迁移后不再发布空的 `javadocJar`，尚未引入 Dokka。

## 模块与构建产物

| 模块 | 用途 | Maven 坐标 |
|---|---|---|
| 根 `java-library` | 不依赖 Android 的 Kotlin/JVM DTO、金额/时间/预算规则、自动记账数据协议 | `com.qianji.sdk:qianji-sdk-core:20261129233546` |
| `:sdk` (`android-library/`) | Kotlin Android Intent 适配、调用者显式提供数据库副本的只读 reader | `com.qianji.sdk:qianji-sdk-android:20261129233546` |

核心库有 24 个 Kotlin 生产源文件，Android 适配有 3 个 Kotlin 生产源文件。公开的 Java `getX()`、`builder()`、静态常量与静态方法调用方式保留；下文继续使用 Java 示例，`src/test/java/` 和 `tools/consumer-smoke/app/src/main/java/` 保持 Java，作为互操作验证。

Android library 的 namespace 为 `com.qianji.sdk.android`，`minSdk=26`，Java/Kotlin JVM 目标仍为 17；library 本身不声明 targetSdk。随附 consumer smoke app 对齐 `qianji-lite`：`minSdk=26`、`targetSdk=35`、`compileSdk=36`、Java 17。SDK 不要求任何权限，也不自动注册 Activity、Service、Receiver 或 Provider。

本地构建与 Maven 仓库输出位置：

- 核心 JAR：`build/libs/qianji-sdk-20261129233546.jar`
- Android AAR：`android-library/build/outputs/aar/sdk-release.aar`
- Maven 仓库：`build/repo/`

构建示例（本机 Gradle 9.7.1）：

```bat
tools\verify-build.bat
```

或单独运行：

```bat
gradle --offline --no-daemon -p . check jar :sdk:assembleRelease publishCorePublicationToSdkLocalRepository :sdk:publishAndroidPublicationToSdkLocalRepository
gradle --offline --no-daemon -p tools/consumer-smoke :app:assembleDebug
```

Gradle 插件、Kotlin stdlib 和 Android SDK 必须已安装/缓存；离线构建不会下载缺失构件。首次配置新环境时，先去掉 `--offline` 联网执行上述 Gradle 命令，补齐依赖后再使用离线脚本。当前构建配置使用 Gradle 9.7.1、Kotlin Gradle Plugin（KGP）2.2.10、AGP 9.2.1、JDK 21，产出 JVM 17 字节码；Android SDK 为 API 36 / Build Tools 36.0.0。核心模块应用 `org.jetbrains.kotlin.jvm`；Android 模块使用 AGP 9.2.1 built-in Kotlin，根项目以 `id("com.android.library") apply false` 统一解析 AGP，已移除 `android.builtInKotlin=false`。Consumer 样例位于 `tools/consumer-smoke/`，通过本地 Maven 仓库使用 `com.qianji.sdk:qianji-sdk-android:20261129233546`，用于验证发布后的 AAR/POM 依赖链。`SdkSelfTest` 通过根 `check` 的 `verifyCore` 执行，标准 `test` 任务不运行；Android smoke app 的 `SmokeChecks` 使用私有缓存目录里的合成 SQLite 文件，并检查 Intent Parcel 往返、解析及宿主分发语义。

## 集成

在 Android 项目的 `settings.gradle(.kts)` 配置 Google 与 Maven Central，并添加本地仓库：

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("../qianji-sdk/build/repo") }
    }
}
```

按需依赖核心库或 Android AAR：

```kotlin
dependencies {
    implementation("com.qianji.sdk:qianji-sdk-core:20261129233546")
    implementation("com.qianji.sdk:qianji-sdk-android:20261129233546")
}
```

Kotlin 版新增 Kotlin stdlib 运行时依赖；通过 Maven 坐标集成时，POM 和 Gradle module metadata 会传递核心库及 stdlib 依赖，一般只需声明 Android 坐标。AAR 本身只包含 Android 适配类，不内嵌核心 JAR 或 stdlib；手工用 `files("sdk-release.aar")` 引入时，还必须单独引入核心 JAR 和所需 Kotlin stdlib 运行时，因为文件依赖不会读取 POM。手工使用核心 JAR 时同样需要将 stdlib 加入 classpath。也可以通过 Gradle project dependency 直接引用 `:sdk`。集成到真实项目时，仓库相对路径需按项目布局调整。

### 最小调用

纯 Java 预算计算（金额单位是元等主单位，不是分）：

```java
import com.qianji.sdk.data.Bill;
import com.qianji.sdk.data.BillTypes;
import com.qianji.sdk.data.Budget;
import java.math.BigDecimal;

Bill bill = Bill.builder().billId(42L).bookId(-1L).userId("")
        .type(BillTypes.SPEND).money(new BigDecimal("12.50")).build();
Budget budget = Budget.builder().money(new BigDecimal("100.00"))
        .used(bill.getMoney()).build();
BigDecimal remaining = budget.getLeft(); // 87.50
```

Android 新协议数据转换与请求处理（Intent 只创建不发送；接收方仅在完成自己的调用者校验后调用同步 `handle`）：

```java
import android.content.Intent;
import com.qianji.sdk.android.AutoRecordIntents;
import com.qianji.sdk.autorecord.AutoRecordBill;
import com.qianji.sdk.autorecord.AutoRecordDispatcher;
import com.qianji.sdk.autorecord.AutoRecordRequest;
import com.qianji.sdk.autorecord.AutoRecordResult;
import java.math.BigDecimal;

AutoRecordBill candidate = AutoRecordBill.builder()
        .amount(new BigDecimal("12.50")).type(AutoRecordBill.TYPE_EXPENSE)
        .timestampMillis(1793520000000L).sourceApp("example.source").build();
AutoRecordRequest request = new AutoRecordRequest("host-event-123", candidate);
Intent intent = AutoRecordIntents.createRequestIntent("com.example.consumer", request);

AutoRecordDispatcher dispatcher = new AutoRecordDispatcher(incoming -> {
    // Runnable research example: cancel without storing anything.
    // Replace with host consent/resolution/storage and return SAVED only after commit.
    return AutoRecordResult.of(AutoRecordResult.Status.CANCELED);
}, 256, 300000);
AutoRecordResult outcome = AutoRecordIntents.handle(intent, dispatcher);
```

`handle` 在当前线程同步调用宿主；Android Receiver 不应在主线程里直接执行可能阻塞或弹 UI 的回调。生产接收端应验证调用者并将工作交给合适的后台/前台组件，且不得把本地返回值当跨应用回执。请只在宿主事务确实提交后返回 `SAVED`；若发生异常且提交结果不确定，使用 `UNKNOWN_OUTCOME`。

读取调用者提供的静止数据库副本；建议在后台线程查询。`BudgetPeriod` 返回的 `TimeRange` 两端均包含，而 `readBills` 使用半开区间，所以结束秒要显式加一：

```java
import com.qianji.sdk.android.store.QianjiDatabaseReader;
import com.qianji.sdk.data.Bill;
import com.qianji.sdk.data.BudgetPeriod;
import com.qianji.sdk.data.Scope;
import com.qianji.sdk.data.TimeRange;
import java.io.File;
import java.util.List;
import java.util.TimeZone;

TimeRange range = BudgetPeriod.month(2026, 11)
        .toTimeRange(TimeZone.getTimeZone("Asia/Shanghai"), 1);
try (QianjiDatabaseReader reader = QianjiDatabaseReader.openReadOnly(
        new File("/caller-provided/consistent-snapshot.db"))) {
    List<Bill> bills = reader.readBills(Scope.of("", -1L), range.getStartInSec(),
            Math.addExact(range.getEndInSec(), 1L), 100);
}
```

最后一段示例中的路径由调用者替换；SDK 不会创建该文件或请求其它应用的数据访问权限。

## API 清单

### 核心数据与计算：`com.qianji.sdk.data`

- `Book`、`Category`、`Bill`、`Budget`：不可变 DTO 和 Builder；保留已核实字段，金额使用主币种单位 `BigDecimal`，原始 JSON 文本保持 opaque。
- `Scope`：显式 `userId + bookId` 过滤条件；默认账本 `bookId=-1` 按用户过滤，共享账本按账本过滤。过滤条件不代表身份认证或授权。
- `BillTypes`：核实过的旧类型常量与有限分类谓词；不为未知类型猜测语义。
- `Money`、`CurrencyValues`、`BillAmounts`：十进制运算和显式币种值适配，不隐式乘 100。
- `BudgetPeriod`、`TimeRange`、`EpochTime`：月份/年份周期、秒级时间范围和毫秒转换。月起始日只接受 1–28；原始日期范围编码未确认时不解析。
- `DataExample`：Kotlin 实现的最小 JVM 用法示例，保留 Java 可调用的静态 `main`。

### 自动记账协议：`com.qianji.sdk.autorecord`

- `AutoRecordBill`、`AutoRecordNode`：不可变传输 DTO；不包含账本、分类或资产的已解析 ID。
- `AutoRecordParser`、`AutoRecordParseResult`：纯 JVM 通知解析 `parse`，以及调用者提供的详情文本 `parseLines` / 节点快照 `parseNodes` 和候选补全 `enrich`；要求宿主显式提供事件时间，不采集屏幕、读取截图或访问存储。
- `AutoRecordDeduplicator`：按来源和明确订单号，或候选稳定字段的 SHA-256 指纹抑制重复采集；有容量、固定保留期和可注入时钟，仅在当前进程内生效。
- `AutoRecordRequest`、`AutoRecordResult`、`AutoRecordHost`、`AutoRecordDispatcher`：宿主回调和进程内请求去重。请求 ID 只提供幂等关联，不认证发送方；`SAVED` 只能在宿主事务提交后返回，异常或不确定结果使用 `UNKNOWN_OUTCOME`。
- `AutoRecordProtocol`：`encode` / `decode` 以及带 `requestId` 的 `encodeRequest` / `decodeRequest`，使用带版本号的 primitive-extra 格式。金额和手续费是 decimal String；时间戳明确为 `timestampMillis`；树节点用七个并列 `String[]` / `int[]` 字段传输。
- `com.qianji.sdk.android.AutoRecordIntents`：创建/解码定向 Intent，以及在宿主已完成调用者校验后调用 `handle`；`AutoRecordReceiver.receive(Intent, Host)` 提供可信检查、账单 DTO 交付与稳定接收结果。SDK 不注册接收器；消费端必须自行决定接收方式、后台调度、用户确认、存储和发送者验证。

此格式使用新 action `com.qianji.sdk.autorecord.RECORD`，版本为 1。它与旧 `com.mutangtech.qianji.auto.GET_BILL_INFO` / `billInfo` Parcelable **不兼容**：旧 Parcelable 依赖原始类名与 Parcel 布局，重命名包空间不能保持兼容；本 SDK 不提供同名影子类。需要互操作的宿主须在自己拥有且可信的边界上显式转换字段。`sourceApp`、`from`、节点 package 与 Intent 显式目标包都不能认证发送方；跨应用使用前应选择经过认证的传输，并在读取 extras 前完成校验。解码会严格检查 action、版本、字段原生类型、数值边界和节点数组，错误信息不回显输入值。

### 自动记账解析与宿主结果

纯 JVM 解析示例：

```java
import com.qianji.sdk.autorecord.AutoRecordParser;
import com.qianji.sdk.autorecord.AutoRecordParseResult;

AutoRecordParseResult parsed = AutoRecordParser.parse(
        "example.source", "支付成功 金额：￥12.50", 1793520000000L);
if (parsed.isSuccess()) {
    // parsed.getBill() is a reviewable candidate, not proof that a transaction occurred.
} else {
    // parsed.getBill() == null; parsed.getCode() is a stable enum, without source text.
}
```

解析器接受含 `支付成功` / `付款成功` / `支出成功`、`paid` / `payment successful` / `purchase successful` 的支出消息，或 `收款成功` / `收款到账` / `收入到账`、`received` / `income received` 的收入消息。只解析带 `¥` / `￥` 或 `金额` / `amount` 标签的单一金额；失败、取消、未完成状态优先拒绝，多金额即使相等也返回歧义。退款、转账、还款、报销和明确的其他币种交给宿主专用解析器。此规则是有限启发式，不能证明付款完成，也不承诺识别任意通知模板。

通知入口 `parse` 的 `sourceApp` 最长 128、`text` 最长 4096 UTF-16 单元；金额不接受正负号、分组、指数、前导零、超过两位小数或截断。通知入口不保留原始文本。

`parseLines` 输入 `sourceApp` 最长 128 个 UTF-16 单元；最多 256 行，每行最长 4096、累计文本最长 32768（均为 UTF-16 单元），拆分后最多 512 个非空片段。详情金额仅接受 CNY/RMB/元且必须恰为两位小数；必须有显式订单号，或同时有成功状态与有效日期时间。订单号为 1–128 个 ASCII 字符 `[A-Za-z0-9._:-]` 且至少含一个数字。方向由金额正负号或明确收款语义决定；不会把页面时间转换为账单时间。失败码为 `INVALID_SOURCE`、`INVALID_TIMESTAMP`、`EMPTY_TEXT`、`INVALID_TEXT`、`INVALID_NODES`、`INVALID_BILL`、`UNSUPPORTED_TRANSACTION`、`UNSUCCESSFUL_TRANSACTION`、`TYPE_NOT_RECOGNIZED`、`AMOUNT_NOT_FOUND`、`AMBIGUOUS_AMOUNT`、`INVALID_AMOUNT`、`INSUFFICIENT_EVIDENCE`、`SUSPECTED_LIST`、`INVALID_ORDER_ID`、`INVALID_DETAILS`；成功为 `NONE`。旧 `parse(String, String, long)` 的通知解析和错误码保持不变。

详情行解析与采集抑制示例（内容均为合成数据）：

```java
import com.qianji.sdk.autorecord.AutoRecordDeduplicator;
import java.util.Arrays;

// 在同一已认证的采集/账本上下文中复用实例，不要每次事件都重新创建。
AutoRecordDeduplicator observations = new AutoRecordDeduplicator(256, 300000);
AutoRecordParseResult detail = AutoRecordParser.parseLines("com.tencent.mm",
        Arrays.asList("账单详情", "支付成功", "-￥12.50",
                "交易单号：SYNTHETIC202611290001", "商品说明：测试午餐",
                "商户名称：测试商户", "支付时间：2026-11-29 12:30:00",
                "支付方式：测试余额"), 1795926600000L);
if (detail.isSuccess() && !observations.isDuplicateAndRemember(detail)) {
    AutoRecordBill candidateForReview = detail.getBill();
    String observedOrderId = detail.getOrderId();
    // 交给宿主确认；此处没有保存账单。
}
```

`parseLines` 要求详情锚点，保守拒绝未完成状态、方向冲突、金额歧义和疑似列表页；提取明确标签下的订单号、商品说明、商户、支付方式及时间原文。`parseNodes` 检查调用者提供的 `AutoRecordNode` text 和与 text 不同的 contentDescription；节点元数据也计入累计长度，并保留成功候选的节点快照。重复出现的金额或订单标签会被保守拒绝，宿主应避免重复传入同一页面内容。页面时间只作为 `timeText`，不会隐式转换时区或替换宿主提供的 `timestampMillis`。`enrich(AutoRecordBill)` 从候选已有节点中补齐空的说明、商户、时间原文和相应收支资产提示，保持金额、类型、时间戳、来源、手续费及其它已有字段；节点金额可缺省，但与已有候选冲突时拒绝。

`AutoRecordDeduplicator` 提供两个构造器 `(int capacity, long retentionMillis)` 和可注入单调毫秒时钟的 `(int, long, LongSupplier)`，以及 `isDuplicateAndRemember(AutoRecordParseResult)`、`isDuplicateAndRemember(AutoRecordBill, String orderId)`、`size()`、`clear()`。容量范围 1–10000、保留期 1–86400000 毫秒，时钟回退会被钳制。首次观察就记录，重复观察不会延长保留期；容量满时淘汰最早记录。优先使用 `sourceApp + 明确订单号`，即使候选内容变化也视为相同观察；没有订单号时使用金额、类型、时间戳、来源、手续费、说明、from、资产提示、商户与 timeText 的指纹，保留 null/空串差异，不包含节点和 matcher。缓存只保留 SHA-256 键和时间。它只抑制重复采集，不能证明账单已保存；订单号可能重复使用，指纹也可能误合并相似交易。每个认证主体/账本/采集上下文应使用独立实例。保存失败、重试和长期幂等由下述 Dispatcher 与宿主事务处理，不能仅以观察缓存作为已保存状态。

请求使用 `AutoRecordRequest(requestId, bill)`。ID 是 1–128 字符的 ASCII `[A-Za-z0-9._:-]`，由宿主在同一认证和账本上下文中稳定分配；重试必须复用同一 ID 和完整 DTO。每次生成新 UUID、改变节点快照或修改候选都可能改变去重结果。候选类型常量 `TYPE_REIMBURSEMENT=5` 保留原协议数字；它对应数据层的 `BillTypes.REIMBURSABLE=5`，不能机械映射到 `BillTypes.REIMBURSEMENT=21`。

| 结果 | Dispatcher 的行为 |
|---|---|
| `SAVED` | 宿主声明已提交；保留结果并抑制重复调用 |
| `CANCELED` | 宿主声明已取消；同样保留，重复请求不会再次询问 |
| `UNKNOWN_OUTCOME` | 可能已有副作用；保留结果，交给宿主核对，避免盲目重试 |
| `BUSY` / `VALIDATION_ERROR` / `INFRASTRUCTURE_ERROR` | 宿主保证没有副作用；释放请求 ID，允许修复后重试 |
| `DUPLICATE` | 已有终态结果；`getOriginalStatus()` 返回原来的 `SAVED` / `CANCELED` / `UNKNOWN_OUTCOME` |
| `ID_CONFLICT` | 同一 ID 对应不同候选；不调用宿主 |
| `INVALID_REQUEST` | 空请求或 Android 请求解码失败；不调用宿主 |

同 ID 的在途请求返回 `BUSY`，不同 ID 可并行处理；宿主须自行保证存储线程安全。回调在调用线程执行，不提供 UI、调度队列或跨应用回执。回调抛出 `RuntimeException`、返回 null 或返回不属于宿主结果的状态时，按 `UNKNOWN_OUTCOME` 处理，不回显异常内容。JVM `Error` 不被吞掉。

Dispatcher 容量可设为 1–10000、保留期为 1–86400000 毫秒；容量满时返回 `BUSY`，不淘汰未过期记录。保留期从回调完成开始，重试不延期；在途记录不因超时被释放。完成后的缓存仅保存请求 ID、SHA-256 内容指纹和状态；到期记录在下一次分发时清除。每个已认证宿主上下文复用一个实例。到期、进程重启或重新创建实例均允许再次处理；跨重启的幂等和写入原子性必须由宿主在同一个数据库事务中实现。

候选金额范围 `(0, 9999999999.99]`，手续费 `[0, amount]`；时间戳范围 `[0, 253402300799999]` 毫秒，支持类型 `0/1/2/3/5`。DTO 的节点数最多 256、总文本最多 32768 UTF-16 单元；错误与 `toString()` 不回显金额、描述或请求 ID。`encodeRequest` 仅在 v1 候选字段上新增 `requestId`，原 `encode/decode` 保持可用；`decodeRequest/handle` 必须有合法 ID。

### Android 宿主接收入口

```java
import com.qianji.sdk.android.AutoRecordReceiver;

// transportVerified 来自宿主已验证的 IPC/组件边界，不得取自 Intent extras 或 sourceApp。
// pendingCandidates 是宿主管理的待确认队列；这个示例不提交账单。
AutoRecordReceiver.ReceiveResult received = AutoRecordReceiver.receive(intent,
        new AutoRecordReceiver.Host() {
            @Override public boolean isTrusted() { return transportVerified; }
            @Override public boolean isDuplicate(AutoRecordBill bill) {
                return false; // 可接入宿主自己的有界采集抑制策略。
            }
            @Override public void onBill(AutoRecordBill bill) {
                pendingCandidates.add(bill);
            }
        });
```

`receive` 在读取 action / extras 前调用 `Host.isTrusted()`；只有可信且 payload 合法才执行 `isDuplicate`，未重复才交给 `onBill`。接收 bill-only v1 payload，也接受 `createRequestIntent` 生成的候选字段，但不会将 requestId 自动交给 Dispatcher。需要请求重试门禁时，宿主应在完成信任验证后调用 `AutoRecordIntents.handle`。

返回值是固定枚举：`ACCEPTED`、`DUPLICATE`、`UNTRUSTED`、`UNSUPPORTED_ACTION`、`INVALID_PAYLOAD`、`CALLBACK_FAILED`、`HOST_CHECK_FAILED`。宿主检查/回调的运行时异常转成上述结果，不携带异常文本。`ACCEPTED` 只证明回调正常返回；`CALLBACK_FAILED` 也不能证明没有副作用。结果仅在本地返回，不是跨应用回执。回调在当前线程执行，宿主负责调度、背压和广播生命周期。SDK 不写 Manifest 组件、不请求权限、不启动服务或 UI，不保存候选。

同应用广播在支持的平台应由宿主动态注册 `RECEIVER_NOT_EXPORTED`；跨应用或旧平台须由宿主在外层选择受系统强制的认证机制，例如自有签名权限或经过验证的 IPC。`Intent.setPackage` 仅选定接收方，不能证明发送方身份；`isTrusted` 这个 hook 也不会自动认证。Consumer smoke 在 API 33+ 注册非导出接收器，发出定向广播并用 latch 等待真实 `onReceive`，不依赖原 App。

### 旧桥接已覆盖的能力与 SDK 边界

| 本地只读研究确认的旧行为 | SDK 的集成边界 |
|---|---|
| Receiver 读取旧 `billInfo` 后启动原浮窗 Service | 使用独立包空间、primitive extras 和显式宿主回调；不打包原组件 |
| Helper 写全局配置、开关和权益回调 | 宿主自行控制授权、开关、确认与生命周期 |
| Parser 从节点、说明和启发式字段生成候选 | JVM `parseLines` / `parseNodes` / `enrich` 处理调用者提供的详情快照，拒绝缺少证据或存在歧义的页面 |
| 发送缓存和数据库近似重复判断 | 明确区分发送抑制、请求缓存和持久幂等；单号不自动视为唯一保存键 |
| 浮窗先处理资产再保存账单、日志及同步 | 宿主负责事务与保存结果；接收到广播和出现成功提示均不作 SDK 保存证明 |

`qianji-lite` Java 工程和 `apk-src` 的 Receiver `exported` 配置不一致，不能仅凭参考源码推断最终 APK 的跨应用可达性；本轮没有修改、重建或运行旧包。

### Android 只读存储：`com.qianji.sdk.android.store`

`QianjiDatabaseReader.openReadOnly(File snapshot)` 接收调用者显式提供的数据库文件，并以 `OPEN_READONLY` 打开；提供：

- `getSourceSchemaVersion()`：报告文件中的原始 `PRAGMA user_version`，不表示 SDK schema。
- `readBooks(Scope, int limit)`
- `readBills(Scope, long startInclusiveSec, long endExclusiveSec, int limit)`：半开秒级区间，使用 `STATUS <> 0`，排除状态 0 和 SQL NULL。
- `readCategories(Scope, int limit)`
- `readBudgets(Scope, int limit)`
- `close()`：可重复关闭；查询与关闭串行化。

所有查询 limit 为 1–1000。打开时要求四个原表及必需列存在，不迁移、不初始化、不修复文件。查询使用固定列和绑定参数，列表不可修改，结果脱离数据库句柄。调用者应提供已一致化且静止的数据库副本；单独复制正在使用 WAL 的主文件可能遗漏已提交数据。

## 已知限制与安全边界

- 这是经过筛选的研究实现，不是原 App 的完整业务层，也不承诺与所有钱迹版本、数据库变体或 Parcelable 实现兼容。
- Kotlin 迁移保留公开 Java `getX()`、`builder()`、静态常量和静态方法调用方式，不承诺与旧 Java 版字节码逐项相同；产物会新增 `Companion`、Kotlin metadata 及编译器生成的 synthetic 等成员。
- `Money.add/subtract` 在 Java 显式传入 null varargs 数组时，异常消息与旧版存在差异；`amount` 与 `others` 数组同时为 null 时，判空先后次序也有差异。合法 varargs 调用的 ABI 不变。
- Reader 不会自动定位或打开钱迹的私有数据，不执行 SQL 写操作；但只读打开不是对恶意 SQLite 文件或文件系统的沙箱。调用者负责副本来源与一致性。
- Reader 不验证 caller、用户、账本成员或权限；`Scope` 只限制查询结果。Book owner/member 字段仅按精确字符串比较，不代表授权判定。
- Reader 无分页、完整性扫描、JSON 解码、统计/汇总、成员列表语义或自动账本合成。`readBudgets` 仅映射预算表持久化列，`used` 等汇总值保持默认零，直接调用其 `getLeft()` 不代表实际剩余预算。缺少列/表、类型约束异常和其它 schema 差异会导致打开失败。
- 原库 `MONEY` 是 SQLite REAL；转 `BigDecimal.valueOf(double)` 不能恢复此前已丢失的十进制精度。金额以 major unit 表示，调用者自行决定展示精度/舍入策略。
- 账单秒时间有源码与字节码证据；预算 `CREATETIME` 的秒单位尚未独立确认。`TYPE_DATE_RANGE=3` 保留类型但不推测其 `TYPE_INFO` 格式；不完整或存疑的旧业务汇总逻辑未照搬。
- 自动记账解析覆盖有限的 CNY 通知与详情快照，不提供无障碍/通知/OCR 采集服务、通用规则引擎、资产匹配或账单持久化。详情中的明确订单号只作为页面锚点，不能证明交易成功；启发式可能误判或漏判，候选仍需宿主确认。无障碍节点内容可能包含敏感个人数据；采集、保留、传输、授权与用户确认都由 host 应用负责。matcher 字段仅传递标签，不执行正则或资产解析。采集去重与 Dispatcher 均为有界进程内缓存，持久幂等必须由宿主事务保证。
- 本项目未包含 keystore、账号数据、用户数据库、原 App 资源或原组件声明。

## 验证范围

`tools/verify-build.bat` 依次运行核心 JVM 检查、JAR/AAR 打包与本地 Maven 发布，再运行独立 Android consumer 构建。Smoke app 的运行检查只对自行创建的合成数据库执行，并检查只读查询前后 fixture 主文件 SHA-256 一致、Intent 的 Android Parcel 往返及非法输入拒绝。若未运行模拟器，则只证明 consumer 能编译，不代表 Android runtime 行为已验证。

本轮 Kotlin 迁移（版本 `20261129233546`）已完成验证：24 个 core 和 3 个 Android 生产源文件均为 Kotlin，对应生产 Java 已移除；原有 Java 测试、Java consumer 和 Manifest 保持不变。`verifyCore` 输出 `PASS: 233 core checks, 155 auto-record checks`；旧版预编译 Java 测试在不重新编译的情况下直接链接新版 Kotlin JAR，也通过相同检查，`DataExample` 输出与旧版一致。

根 `check`、JAR、Android release AAR、`:sdk:lintRelease` 及两个本地 Maven publication 全部成功。Android lint 为 0 错误、1 条 compileSdk 更新提示；Gradle 仍有弃用提示。独立 Java consumer 的 `assembleDebug` 成功，实际依赖链为 `qianji-sdk-android:20261129233546` → `qianji-sdk-core:20261129233546` 与 `kotlin-stdlib:2.2.10`。新版 APK 在 API 36 模拟器运行输出 `PASS: 107 Android checks (Intent parcel + receiver + broadcast + parser + read-only SQLite)`，PASS 日志和界面截图已保留。

使用 `javap` 对发布后的 JAR/AAR 与旧 Java 产物进行结构化对照：35 个原公开类、388 个原公开成员的 JVM 描述符、静态/实例标志、常量及 varargs 等检查通过，未发现缺失或不兼容项。该检查不要求 Kotlin 新增的 Companion、metadata、synthetic 成员或原 final 类上新增的方法 final 标志与旧版相同；已知 null varargs 行为差异见上文。

本轮证据保留在本地 `build/verification/kotlin-20261129233546/`，被 Git 忽略，不随源码仓库上传：

- `sdk-build.log`：核心检查、JAR/AAR、lint 与本地 Maven 发布。
- `precompiled-java-tests.log`：旧 Java 测试字节码直接调用 Kotlin 产物的结果。
- `consumer-build.log`：独立 Java consumer 构建及 stdlib 传递依赖。
- `consumer-runtime.log`、`consumer-smoke-pass.png`：API 36 实际运行 PASS 日志与截图。
- `jvm-abi-20261130003000/results/abi-report.json`：发布产物的 Java API 对照，旧测试另见上述独立日志。

当前 Kotlin 改动保留在本地工作区，本轮未提交或推送。以下旧 Java 版结果仅作为历史基线。

旧 Java 版（20261129）历史验证基线：`verifyCore` 输出 `PASS: 233 core checks, 155 auto-record checks`；根 `check`、JAR/AAR 打包、`:sdk:lintRelease` 与两个本地 Maven publication 全部成功。当时 Android lint 为 0 错误、1 条提示（可用 compileSdk 37，本项目保持 API 36）。旧 Java 版 Javadoc 生成成功，输出 100 条注释缺失类警告；当时 Gradle/AGP 另有弃用提示。

旧 Java 版的独立 consumer 仅声明 `com.qianji.sdk:qianji-sdk-android:20261129`，当时实际解析依赖链为该 AAR → `qianji-sdk-core:20261129`，`assembleDebug` 成功。在 `farm_api36` 实际安装并运行后，日志及界面均输出 `PASS: 107 Android checks (Intent parcel + receiver + broadcast + parser + read-only SQLite)`。这些历史检查包含：账单/请求 Intent Parcel 往返与非法类型拒绝；未信任时零 action/extras 读取；宿主异常、重复与回调语义；非导出接收器的真实定向广播；详情解析与固定 TTL 去重；合成 SQLite 只读查询前后 SHA-256 一致。

旧 Java 版的最终核心 JAR 为 58,799 bytes（33 个 class 条目），Android AAR 为 13,588 bytes（6 个 class 条目，均含内部类）；这些数值不代表本轮 Kotlin 产物。当时本地 Maven 产物与构建输出逐字节一致；归档中仅有 `com.qianji.sdk` 类，无 keystore、凭据或数据库文件条目。旧版 POM 与 Gradle module metadata 均保留核心 JAR 的传递依赖。该历史验证证据保留在原本地工作区的 `build/verification/integration-20261129-212437/`，该目录与构建产物均被 Git 忽略，不随独立源码仓库上传：

- `sdk-build.log`：SDK 构建日志。
- `consumer-build.log`：Consumer 构建及依赖链。
- `consumer-runtime.log`：模拟器运行日志。
- `consumer-smoke-pass.png`：最终 PASS 截图。
- `artifact-audit.json`：产物大小、SHA-256 与类清单。
- `readonly-boundary.json`：五个旧子项目基线比对，未发现基线业务文件改动或删除；差异仅为 `.git` / `.mimosa` 元数据。

独立克隆后，请按前文命令自行生成 JAR、AAR、本地 Maven 仓库并运行 consumer smoke。当前未发布到 Maven Central、GitHub Packages 或 GitHub Release；示例中的 Maven 坐标需要先在本地构建发布。

上述旧 Java 版验收使用 ADB 与 MCP 截图，未启动网页操作台。尚未覆盖 API 26–35 的设备运行、跨应用认证传输或真实用户数据库；不据此承诺任意支付页面模板或旧 Parcelable 协议兼容。

本轮 Kotlin 迁移已采用 AGP 9.2.1 built-in Kotlin 并移除旧 Java-only 配置 `android.builtInKotlin=false`；stdlib 是当前实现的运行时依赖。后续升级 KGP/AGP 时，需重新核对 JVM 17 目标、Java 互操作与发布元数据。
