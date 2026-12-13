# خطة تطوير بيئة Linux في Antigravity Mobile MVP

مقارنة عملية بين بيئة التشغيل الحالية في التطبيق (**Debian 13 Trixie ARM64 داخل `proot`**) وبيئة السحابة القياسية (**Ubuntu 24.04.5 LTS DevBox**)، مع خطوات مقترحة لنقل نقاط القوة والاستقرار إلى الموبايل.

---

## نظرة سريعة على البيئتين

| العنصر | بيئة الموبايل (`antigravity-mobile-mvp`) | بيئة السحابة (Ubuntu 24.04.5 LTS) |
| :--- | :--- | :--- |
| **النظام** | Debian 13 (Trixie) `aarch64` عبر `proot` | Ubuntu 24.04.5 LTS (Noble) `x86_64` |
| **النواة / الصلاحيات** | نواة أندرويد (معزولة عبر `libproot.so`) | نواة Linux `6.18.65` |
| **الذاكرة (RAM)** | مقيدة بذاكرة الهاتف و Phantom Process Killer | ~7.8 GiB RAM + 8 GiB Swap |
| **أبرز المميزات** | جسر أندرويد (`agy-android`) + محاكي `dotprod_compat.c` | أدوات بحث وبناء سريعة + بيئة معرّفة للـ Agent |

---

## التطويرات المقترحة

### 1. تزويد البيئة بالأدوات التي تسرّع عمل الـ AI Agent
في بيئة السحابة يعتمد الـ Agent على أدوات سريعة وخفيفة للبحث والتعامل مع Git والمشاريع. يُقترح إضافتها في [`DebianInstaller.java`](src/com/ahmed/agyhub/mobile/linux/DebianInstaller.java):

- **`ripgrep` (`rg`) و `fd-find`:** البحث بهما أسرع عشرات المرات من `grep` و`find` التقليديين، مما يقلل استهلاك المعالج والبطارية على الهاتف.
- **`gh` (GitHub CLI):** لتمكين الـ Agent من إدارة المستودعات والـ Pull Requests مباشرة من الطرفية.
- **`procps` و `lsof`:** لمراقبة العمليات النشطة والمنافذ المفتوحة بسهولة.
- **`uv`:** كبديل فائق السرعة لـ `pip` لتثبيت حزم Python على معمارية `ARM64` بأقل وقت واستهلاك للطاقة.

### 2. منع تعليق الأوامر وحل مشاكل `proot` الشائعة
في [`ProotProcessFactory.java`](src/com/ahmed/agyhub/mobile/linux/ProotProcessFactory.java) و [`RootfsConfigWriter.java`](src/com/ahmed/agyhub/mobile/linux/RootfsConfigWriter.java):

- **ضبط `PAGER=cat` و `GIT_PAGER=cat`:** لمنع توقف أوامر مثل `git log` و `git diff` في انتظار إدخال المستخدم (`less`) عند تشغيلها عبر الـ Agent في الخلفية.
- **ربط `/dev/shm` بمجلد قابل للكتابة:** مثل ربط `linux-tmp/shm` إلى `/dev/shm` داخل `proot`، لأن مكتبات Python (`multiprocessing`) و Node.js/Chromium تحتاج مساحة ذاكرة مشتركة قابلة للكتابة لتجنب الانهيار أو البطء.
- **تحديد سقف الذاكرة وتوازي البناء:** في [`HubProcessFactory.java`](src/com/ahmed/agyhub/mobile/service/HubProcessFactory.java) وبيئة التشغيل:
  - تحديث `NODE_OPTIONS` ليشمل `--max-old-space-size=1024` (أو قيمة متناسبة مع RAM الهاتف) بجانب `--dns-result-order=ipv4first`.
  - ضبط `MAKEFLAGS="-j2"` لتفادي تجميد الهاتف أو تدخل نظام أندرويد (OOM / Phantom Process Killer) أثناء تجميع الحزم.

### 3. تعريف الـ Agent بقدرات الهاتف تلقائياً (ملف إرشادات دائم)
في بيئة السحابة، يعرف الـ Agent الأدوات المتاحة وقيود البيئة مسبقاً. وبما أن التطبيق يوفّر مجلداً دائماً `/root/.gemini` في [`LinuxPaths.java`](src/com/ahmed/agyhub/mobile/linux/LinuxPaths.java):

- يمكن في [`RootfsConfigWriter.java`](src/com/ahmed/agyhub/mobile/linux/RootfsConfigWriter.java) إنشاء ملف `/root/.gemini/GEMINI.md` (إن لم يكن موجوداً) يوضّح للـ Agent تلقائياً:
  - أوامر جسر أندرويد المتاحة عبر `agy-android` (مثل `battery`, `clip-get`, `notify`, `photo`, `tts`, `location`... إلخ، المعرّفة في [`AgyAndroidCliWriter.java`](src/com/ahmed/agyhub/mobile/linux/AgyAndroidCliWriter.java)).
  - مسارات التخزين المتاحة (`/root/workspace`، `/sdcard`، `/ext_sd`).
  - قيود بيئة `proot` (مثل عدم توفر Docker Daemon، والمعمارية `aarch64`).

### 4. معاينة خوادم الويب المحلية (Local Preview)
عند قيام الـ Agent بتشغيل خادم محلي داخل Debian (مثل FastAPI أو Express أو موقع ثابت على `http://127.0.0.1:8080`)، يمكن ربطه بسلاسة مع `agy-android open` أو تبويب المعاينة المدمج داخل التطبيق لفتح الواجهة واختبارها مباشرة من شاشة الهاتف.
