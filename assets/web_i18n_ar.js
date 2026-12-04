(() => {
  const VERSION = '1';
  if (window.__agyI18nArObserver && window.__agyI18nArVersion === VERSION) {
    return 'already';
  }
  if (window.__agyI18nArObserver) {
    try { window.__agyI18nArObserver.disconnect(); } catch {}
  }
  window.__agyI18nArVersion = VERSION;

  // 1. Typography & RTL/LTR Isolation Styles
  const STYLE_ID = 'agy-i18n-ar-style';
  function ensureStyles() {
    if (document.documentElement.getAttribute('lang') !== 'ar') {
      document.documentElement.setAttribute('lang', 'ar');
    }
    if (document.documentElement.getAttribute('dir') !== 'rtl') {
      document.documentElement.setAttribute('dir', 'rtl');
    }
    if (document.getElementById(STYLE_ID)) return;
    const style = document.createElement('style');
    style.id = STYLE_ID;
    style.textContent = `
      html[lang="ar"], body {
        font-family: 'Noto Sans Arabic', 'Noto Kufi Arabic', 'Roboto', system-ui, -apple-system, sans-serif;
      }
      button, input, textarea, select, [role="dialog"], [role="menu"], [role="tooltip"] {
        font-family: 'Noto Sans Arabic', 'Noto Kufi Arabic', 'Roboto', system-ui, -apple-system, sans-serif;
      }
      pre, code, kbd, samp, .font-mono, .monaco-editor, .monaco-editor *, .xterm, .xterm * {
        font-family: ui-monospace, 'SFMono-Regular', 'JetBrains Mono', 'Roboto Mono', Menlo, Monaco, Consolas, monospace !important;
      }
      pre, code, kbd, samp, .font-mono, .monaco-editor, .xterm, [data-testid="terminal"],
      input[type="url"], input[type="email"] {
        direction: ltr !important;
        unicode-bidi: isolate !important;
        text-align: left !important;
      }
      textarea, input[type="text"], input[type="search"], [contenteditable="true"] {
        unicode-bidi: plaintext;
        text-align: start;
      }
      a[href^="http"] {
        unicode-bidi: isolate;
      }
    `;
    (document.head || document.documentElement).appendChild(style);
  }

  // 2. Curated Natural Arabic UI Dictionary
  const MAP = {
    // Core navigation & actions
    'Antigravity': 'أنتي جرافيتي',
    'New Conversation': 'محادثة جديدة',
    'New conversation': 'محادثة جديدة',
    'Conversations': 'المحادثات',
    'Conversation History': 'سجل المحادثات',
    'Conversation Log': 'سجل المحادثة',
    'Open conversation': 'فتح المحادثة',
    'Archive conversation': 'أرشفة المحادثة',
    'Archive This Conversation': 'أرشفة هذه المحادثة',
    'Conversation Archived': 'تمت أرشفة المحادثة',
    'Conversation Unarchived': 'تم إلغاء أرشفة المحادثة',
    'Delete Conversation': 'حذف المحادثة',
    'Deleted conversation': 'تم حذف المحادثة',
    'Fork': 'تفريع',
    'Fork Conversation': 'تفريع المحادثة',
    'Continue as a new conversation': 'المتابعة كمحادثة جديدة',
    'Open in full conversation': 'فتح في المحادثة الكاملة',
    'Search': 'بحث',
    'Clear Search': 'مسح البحث',
    'Clear search': 'مسح البحث',
    'Close search': 'إغلاق البحث',
    'Close search (Esc)': 'إغلاق البحث (Esc)',
    'Search Conversations': 'البحث في المحادثات',
    'Search settings': 'البحث في الإعدادات',
    'Settings': 'الإعدادات',
    'Advanced Settings': 'إعدادات متقدمة',
    'Advanced': 'متقدم',
    'Back': 'رجوع',
    'Go Back': 'رجوع',
    'Forward': 'تقديم',
    'Go Forward': 'تقديم',
    'Next': 'التالي',
    'Previous': 'السابق',
    'Previous Page': 'الصفحة السابقة',
    'Next Page': 'الصفحة التالية',
    'Close': 'إغلاق',
    'Close Panel': 'إغلاق اللوحة',
    'Close Sidebar': 'إغلاق الشريط الجانبي',
    'Close details': 'إغلاق التفاصيل',
    'Close downloads': 'إغلاق التنزيلات',
    'Close references': 'إغلاق المراجع',
    'Cancel': 'إلغاء',
    'Save': 'حفظ',
    'Saved': 'تم الحفظ',
    'Delete': 'حذف',
    'Remove': 'إزالة',
    'Edit': 'تعديل',
    'Rename': 'إعادة تسمية',
    'Copy': 'نسخ',
    'Copied': 'تم النسخ',
    'Copy Content': 'نسخ المحتوى',
    'Copy Link': 'نسخ الرابط',
    'Copy Path': 'نسخ المسار',
    'Copy path': 'نسخ المسار',
    'Path copied!': 'تم نسخ المسار!',
    'Copy Command': 'نسخ الأمر',
    'Copy command': 'نسخ الأمر',
    'Refresh': 'تحديث',
    'Refreshing...': 'جارٍ التحديث...',
    'Reload': 'إعادة تحميل',
    'Reload app': 'إعادة تحميل التطبيق',
    'Retry': 'إعادة المحاولة',
    'Submit': 'إرسال',
    'Submitting...': 'جارٍ الإرسال...',
    'Send': 'إرسال',
    'Send Now': 'إرسال الآن',
    'Send reply': 'إرسال الرد',
    'Stop': 'إيقاف',
    'Pause': 'إيقاف مؤقت',
    'Resume': 'استئناف',
    'Run': 'تشغيل',
    'Create': 'إنشاء',
    'Creating...': 'جارٍ الإنشاء...',
    'Add': 'إضافة',
    'Apply': 'تطبيق',
    'Confirm': 'تأكيد',
    'Done': 'تم',
    'Dismiss': 'تجاهل',
    'Hide': 'إخفاء',
    'Show': 'عرض',
    'Show more': 'عرض المزيد',
    'Show less': 'عرض أقل',
    'Learn more': 'معرفة المزيد',
    'Open': 'فتح',
    'Open File': 'فتح الملف',
    'Open Diff': 'عرض الفروقات',
    'Open URL': 'فتح الرابط',
    'Open in new tab': 'فتح في تبويب جديد',
    'Open in New Window': 'فتح في نافذة جديدة',
    'Open in external browser': 'فتح في المتصفح الخارجي',
    'Open in side pane': 'فتح في اللوحة الجانبية',
    'Open in tab': 'فتح في تبويب',
    'Open with': 'فتح باستخدام',
    'Download': 'تنزيل',
    'Download File': 'تنزيل الملف',
    'Download PDF': 'تنزيل PDF',
    'Export as PDF': 'تصدير كـ PDF',
    'Share': 'مشاركة',
    'Split': 'تقسيم',
    'Minimize': 'تصغير',
    'Full screen': 'ملء الشاشة',
    'Zoom': 'التكبير',
    'Zoom In': 'تكبير',
    'Zoom Out': 'تصغير',
    'Zoom Level': 'مستوى التكبير',
    'Reset to Default': 'استعادة الافتراضي',
    'Reset All to Defaults': 'استعادة جميع الإعدادات الافتراضية',
    'Reset to preset': 'استعادة الإعداد المسبق',
    'More actions': 'إجراءات إضافية',
    'More options': 'خيارات إضافية',
    'More toolbar actions': 'مزيد من إجراءات الشريط',
    'Actions': 'الإجراءات',

    // Approval & agent controls
    'Approve': 'موافقة',
    'Reject': 'رفض',
    'Allow': 'سماح',
    'Deny': 'منع',
    'Accept': 'قبول',
    'Accept all': 'قبول الكل',
    'Accept Step': 'قبول الخطوة',
    'Always': 'دائماً',
    'Ask': 'اسأل',
    'Thinking...': 'جارٍ التفكير...',
    'Thinking': 'يفكر',
    'Thinking effort': 'مستوى التفكير',
    'Agent': 'الوكيل',
    'Agents': 'الوكلاء',
    'All agents': 'جميع الوكلاء',
    'Agent options': 'خيارات الوكيل',
    'Agent Edits': 'تعديلات الوكيل',
    'Orchestrator': 'المنسّق',
    'Select Model': 'اختيار النموذج',
    'Edit Model': 'تعديل النموذج',
    'Model': 'النموذج',
    'Models Tab': 'تبويب النماذج',
    'Add Model': 'إضافة نموذج',
    'Side Question': 'سؤال جانبي',
    'New Side Question': 'سؤال جانبي جديد',
    'Stop Side Question': 'إيقاف السؤال الجانبي',
    'Delete Side Question': 'حذف السؤال الجانبي',
    'Delete side question': 'حذف السؤال الجانبي',
    'Minimize side question': 'تصغير السؤال الجانبي',
    'Insert into main conversation': 'إدراج في المحادثة الرئيسية',
    'Ask a side question without interrupting the main conversation': 'اطرح سؤالاً جانبياً دون مقاطعة المحادثة الرئيسية',
    'Add Context': 'إضافة سياق',
    'Add context': 'إضافة سياق',
    'Add files': 'إضافة ملفات',
    'Add to Chat': 'إضافة إلى الدردشة',
    'Add screenshot to conversation': 'إضافة لقطة شاشة للمحادثة',
    'Conversation input': 'حقل إدخال المحادثة',
    'Queued messages': 'الرسائل المنتظرة',
    'Queued Messages': 'الرسائل المنتظرة',
    'Cancel Sending Message': 'إلغاء إرسال الرسالة',
    'Cancel Task': 'إلغاء المهمة',
    'Cancel All Tasks': 'إلغاء جميع المهام',
    'Stop Subagent': 'إيقاف الوكيل الفرعي',
    'Stop subagent': 'إيقاف الوكيل الفرعي',
    'Stop All Subagents': 'إيقاف جميع الوكلاء الفرعيين',
    'Delivered to agent': 'تم التسليم للوكيل',
    'Sent Message': 'رسالة مرسلة',
    'Working Section': 'قسم العمل الجاري',
    'Inbox Mode': 'وضع الوارد',
    'Needs Attention': 'يحتاج انتباهك',
    'Needs attention': 'يحتاج انتباهك',
    'Blocked, needs input': 'متوقف، بانتظار إدخالك',
    'User cancelled agent execution.': 'أوقف المستخدم تنفيذ الوكيل.',
    'Agent terminated due to error': 'توقف الوكيل بسبب خطأ',
    'Confirmation required to execute this step': 'مطلوب تأكيد لتنفيذ هذه الخطوة',
    'Good response': 'رد جيد',
    'Bad response': 'رد غير مرضٍ',
    'Context Window': 'نافذة السياق',
    'Context usage': 'استهلاك السياق',
    'Mark All as Read': 'تحديد الكل كمقروء',
    'All': 'الكل',
    'Active': 'نشط',
    'Archived Only': 'المؤرشفة فقط',
    'Only Archived': 'المؤرشفة فقط',
    'Only Automations': 'الأتمتة فقط',

    // Workspaces, Projects, Files & Git
    'All Workspaces': 'جميع مساحات العمل',
    'New Workspace': 'مساحة عمل جديدة',
    'Select workspace': 'اختيار مساحة عمل',
    'Archive Workspace': 'أرشفة مساحة العمل',
    'Project': 'المشروع',
    'Projects': 'المشاريع',
    'Create Project': 'إنشاء مشروع',
    'Archive project': 'أرشفة المشروع',
    'No Project': 'بدون مشروع',
    'No project selected': 'لم يُحدد مشروع',
    'No projects created': 'لا توجد مشاريع بعد',
    'No workspaces open.': 'لا توجد مساحات عمل مفتوحة.',
    'File Explorer': 'مستكشف الملفات',
    'File': 'ملف',
    'Files to edit:': 'ملفات للتعديل:',
    'Artifacts': 'المخرجات',
    'Overview': 'نظرة عامة',
    'Steps': 'الخطوات',
    'Step Type': 'نوع الخطوة',
    'Review': 'مراجعة',
    'Changes': 'التغييرات',
    'Branch Changes': 'تغييرات الفرع',
    'Remote branches': 'الفروع البعيدة',
    'Code Change Summary': 'ملخص تغييرات الكود',
    'Code Preview': 'معاينة الكود',
    'Stage change': 'تجهيز التغيير',
    'Unstage change': 'إلغاء تجهيز التغيير',
    'Discard unstaged changes': 'تجاهل التغييرات غير المجهزة',
    'Added': 'مُضاف',
    'Added (Staged)': 'مُضاف (مُجهّز)',
    'Deleted': 'محذوف',
    'Amend': 'تعديل آخر التزام',
    'Amend succeeded': 'نجح تعديل الالتزام',
    'Commit succeeded': 'تم الالتزام بنجاح',
    'Pull requests': 'طلبات السحب',
    'Issues': 'المشكلات',
    'Filter': 'تصفية',
    'Filters': 'المرشحات',
    'Clear filter': 'مسح التصفية',
    'Sort By': 'ترتيب حسب',
    'Sort Conversations': 'ترتيب المحادثات',
    'Group By': 'تجميع حسب',
    'Toggle Overview Panel': 'تبديل لوحة النظرة العامة',
    'Toggle Side Panel': 'تبديل اللوحة الجانبية',
    'Toggle Sidebar': 'تبديل الشريط الجانبي',
    'Toggle sidebar': 'تبديل الشريط الجانبي',
    'Toggle Terminal Panel': 'تبديل لوحة الطرفية',
    'Sidebar': 'الشريط الجانبي',
    'Customize Sidebar': 'تخصيص الشريط الجانبي',
    'Customize Sections': 'تخصيص الأقسام',

    // Terminal & Commands
    'Terminal': 'الطرفية',
    'New Terminal': 'طرفية جديدة',
    'Open Terminal': 'فتح الطرفية',
    'Split Terminal': 'تقسيم الطرفية',
    'Kill Terminal': 'إنهاء الطرفية',
    'Delete Terminal': 'حذف الطرفية',
    'Insert in terminal': 'إدراج في الطرفية',
    'Connecting to terminal...': 'جارٍ الاتصال بالطرفية...',
    'No active terminals': 'لا توجد طرفيات نشطة',
    'No active terminals. Click + to create one.': 'لا توجد طرفيات نشطة. اضغط + لإنشاء واحدة.',
    'Command': 'الأمر',
    'Command:': 'الأمر:',
    'Commands': 'الأوامر',
    'Commands Outside Sandbox': 'أوامر خارج البيئة المعزولة',
    'Open Command Palette': 'فتح لوحة الأوامر',
    'This command ran in the sandbox.': 'تم تنفيذ هذا الأمر داخل البيئة المعزولة.',
    'Tool Output': 'مخرجات الأداة',
    'Tool arguments': 'وسائط الأداة',
    'Output:': 'المخرجات:',
    'Input:': 'المدخلات:',
    'Full output written to': 'تم حفظ المخرجات الكاملة في',

    // Settings categories & options
    'Account': 'الحساب',
    'Accounts': 'الحسابات',
    'Add account': 'إضافة حساب',
    'Signed-in accounts': 'الحسابات المسجّلة',
    'Appearance': 'المظهر',
    'Dark Theme': 'المظهر الداكن',
    'Application': 'التطبيق',
    'Accessibility': 'إتاحة الوصول',
    'Display': 'العرض',
    'Chat': 'المحادثة',
    'Chat Layout': 'تخطيط المحادثة',
    'Interface Layout': 'تخطيط الواجهة',
    'Layout': 'التخطيط',
    'Keybinding Scheme': 'مخطط الاختصارات',
    'Keyboard shortcuts': 'اختصارات لوحة المفاتيح',
    'Open Keyboard Shortcuts': 'فتح اختصارات لوحة المفاتيح',
    'Customize Shortcuts': 'تخصيص الاختصارات',
    'Notifications': 'الإشعارات',
    'Notification settings': 'إعدادات الإشعارات',
    'Approved Sites': 'المواقع المعتمدة',
    'Denied Sites': 'المواقع المحظورة',
    'Built-in Browser': 'المتصفح المدمج',
    'Browser': 'المتصفح',
    'Browser Subagent': 'وكيل المتصفح الفرعي',
    'Browser Actuation Permissions': 'أذونات التحكم بالمتصفح',
    'Open Browser Setup': 'فتح إعداد المتصفح',
    'Browsing history': 'سجل التصفح',
    'Clear Browsing Data?': 'مسح بيانات التصفح؟',
    'Clear cookies and site data': 'مسح ملفات تعريف الارتباط وبيانات المواقع',
    'Cookies and site data': 'ملفات تعريف الارتباط وبيانات المواقع',
    'Cookies by Site': 'ملفات الارتباط حسب الموقع',
    'Downloads': 'التنزيلات',
    'Cancel download': 'إلغاء التنزيل',
    'Voice Mode': 'وضع الصوت',
    'Dictation': 'الإملاء الصوتي',
    'Dictation languages': 'لغات الإملاء',
    'Voice speed': 'سرعة الصوت',
    'Voice volume': 'مستوى الصوت',
    'Voices': 'الأصوات',
    'Record Audio': 'تسجيل صوت',
    'Cancel recording': 'إلغاء التسجيل',
    'Stop transcription': 'إيقاف النسخ الصوتي',
    'API Keys': 'مفاتيح API',
    'Gemini API Key': 'مفتاح Gemini API',
    'Gemini API key': 'مفتاح Gemini API',
    'Get API key': 'الحصول على مفتاح API',
    'Manage API Key': 'إدارة مفتاح API',
    'Using your Gemini API key': 'يتم استخدام مفتاح Gemini API الخاص بك',
    'Plugins': 'الإضافات',
    'More Plugins': 'المزيد من الإضافات',
    'Show Plugins': 'عرض الإضافات',
    'Show or Hide Plugins': 'إظهار أو إخفاء الإضافات',
    'Plugin details': 'تفاصيل الإضافة',
    'Browse the Marketplace': 'تصفح المتجر',
    'Build with Google': 'البناء مع جوجل',
    'Bundles': 'الحزم',
    'Skills': 'المهارات',
    'Add Skill': 'إضافة مهارة',
    'Delete Skill': 'حذف المهارة',
    'Customize Global Skills': 'تخصيص المهارات العامة',
    'Customizations': 'التخصيصات',
    'Default Customizations': 'التخصيصات الافتراضية',
    'Rules': 'القواعد',
    'Workflow files': 'ملفات سير العمل',
    'Workflow runs': 'تشغيلات سير العمل',
    'Connectors': 'الموصلات',
    'Connections': 'الاتصالات',
    'Add MCP Server': 'إضافة خادم MCP',
    'Add MCP Servers': 'إضافة خوادم MCP',
    'Delete MCP Server': 'حذف خادم MCP',
    'Refresh MCP servers': 'تحديث خوادم MCP',
    'MCP Servers Disabled': 'خوادم MCP معطلة',
    'Configured servers': 'الخوادم المُعدّة',
    'Remote Control': 'التحكم عن بُعد',
    'Open on phone': 'فتح على الهاتف',
    'Environment': 'البيئة',
    'Select Environment': 'اختيار البيئة',
    'Automations': 'الأتمتة',
    'Show Automations': 'عرض الأتمتة',
    'Background Tasks': 'المهام الخلفية',
    'Task Logs': 'سجلات المهمة',
    'Delete Task': 'حذف المهمة',
    'Telemetry': 'بيانات القياس',
    'Danger Zone': 'منطقة الخطر',
    'Global Permissions': 'الأذونات العامة',
    'Access rules': 'قواعد الوصول',
    'Access restricted': 'الوصول مقيد',
    'Read access': 'صلاحية القراءة',
    'Allowed Domains': 'النطاقات المسموحة',
    'Untrusted folders': 'مجلدات غير موثوقة',
    'Developer': 'المطور',
    'Default': 'افتراضي',
    'Custom': 'مخصص',
    'Recommended': 'موصى به',
    'Required': 'مطلوب',
    'Optional': 'اختياري',
    'Status': 'الحالة',
    'Type': 'النوع',
    'Name': 'الاسم',
    'Description': 'الوصف',
    'Version': 'الإصدار',
    'Details': 'التفاصيل',
    'Summary': 'الملخص',
    'Session Summary': 'ملخص الجلسة',
    'Preview': 'معاينة',
    'Web Preview': 'معاينة الويب',
    'Schedule': 'الجدول الزمني',
    'Daily': 'يومياً',
    'Weekly': 'أسبوعياً',
    'Hourly': 'كل ساعة',
    'Weekdays': 'أيام العمل',
    'Repeat every': 'تكرار كل',
    'Last run': 'آخر تشغيل',
    'Next run': 'التشغيل التالي',
    'Last Activity': 'آخر نشاط',
    'Last Updated': 'آخر تحديث',
    'Last Prompt': 'آخر مطالبة',
    'Runs as': 'يعمل بصلاحية',
    'Runs in': 'يعمل في',
    'When it runs': 'وقت التشغيل',

    // Auth, status & empty states
    'Sign in required': 'يلزم تسجيل الدخول',
    'Log in': 'تسجيل الدخول',
    'Continue with Google': 'المتابعة بحساب Google',
    'Continue with Google Cloud': 'المتابعة عبر Google Cloud',
    'Authentication Required': 'المصادقة مطلوبة',
    'Authentication expired': 'انتهت صلاحية المصادقة',
    'Authorization code': 'رمز التفويض',
    'Connected': 'متصل',
    'Not connected': 'غير متصل',
    'Offline': 'غير متصل بالإنترنت',
    'Disabled': 'معطّل',
    'Installed': 'مثبّت',
    'Granted': 'ممنوح',
    'Setup required': 'يلزم الإعداد',
    'Needs re-auth': 'يلزم إعادة المصادقة',
    'Needs reconnect': 'يلزم إعادة الاتصال',
    'Needs relaunch': 'يلزم إعادة التشغيل',
    'Action required': 'يلزم إجراء',
    'Error': 'خطأ',
    'Error Details:': 'تفاصيل الخطأ:',
    'Warning': 'تحذير',
    'Not Found': 'غير موجود',
    'Not available': 'غير متاح',
    'File not found': 'الملف غير موجود',
    'Loading...': 'جارٍ التحميل...',
    'Loading conversations...': 'جارٍ تحميل المحادثات...',
    'Loading plugins...': 'جارٍ تحميل الإضافات...',
    'Loading available plugins...': 'جارٍ تحميل الإضافات المتاحة...',
    'Loading models...': 'جارٍ تحميل النماذج...',
    'Loading MCP servers...': 'جارٍ تحميل خوادم MCP...',
    'Loading customizations...': 'جارٍ تحميل التخصيصات...',
    'Loading logs...': 'جارٍ تحميل السجلات...',
    'Loading bundles...': 'جارٍ تحميل الحزم...',
    'Loading events...': 'جارٍ تحميل الأحداث...',
    'Loading media...': 'جارٍ تحميل الوسائط...',
    'Loading worktrees...': 'جارٍ تحميل نسخ العمل...',
    'Loading trajectory...': 'جارٍ تحميل المسار...',
    'Taking longer than usual to load': 'يستغرق التحميل وقتاً أطول من المعتاد',
    'No matching results': 'لا توجد نتائج مطابقة',
    'No files or folders found': 'لم يُعثر على ملفات أو مجلدات',
    'No plugins available': 'لا توجد إضافات متاحة',
    'No plugins available.': 'لا توجد إضافات متاحة.',
    'No Plugins Available': 'لا توجد إضافات متاحة',
    'No matching plugins found.': 'لم يُعثر على إضافات مطابقة.',
    'No models available': 'لا توجد نماذج متاحة',
    'No environments found': 'لم يُعثر على بيئات',
    'No active computer session': 'لا توجد جلسة حاسوب نشطة',
    'No browser pages open': 'لا توجد صفحات متصفح مفتوحة',
    'No changes to review': 'لا توجد تغييرات للمراجعة',
    'No matching resources found.': 'لم يُعثر على موارد مطابقة.',
    'No resources available': 'لا توجد موارد متاحة',
    'No skills available': 'لا توجد مهارات متاحة',
    'No customizations match your search.': 'لا توجد تخصيصات تطابق بحثك.',
    'There are no customizations enabled.': 'لا توجد تخصيصات مفعّلة.',
    'Nothing is running right now': 'لا يوجد شيء قيد التشغيل حالياً',
    'No runs yet': 'لا توجد تشغيلات بعد',
    'No events recorded': 'لم تُسجّل أحداث',
    'No events recorded.': 'لم تُسجّل أحداث.',
    'No matches on this page.': 'لا توجد نتائج في هذه الصفحة.',
    'No internet. Agent features may not work.': 'لا يوجد اتصال بالإنترنت. قد لا تعمل ميزات الوكيل.',
    'Empty log': 'السجل فارغ',
    'Empty table': 'الجدول فارغ',
    'Are you sure you want to delete this conversation? This action cannot be undone.': 'هل أنت متأكد من حذف هذه المحادثة؟ لا يمكن التراجع عن هذا الإجراء.',
    'Running processes are killed. This cannot be undone.': 'سيتم إنهاء العمليات الجارية، ولا يمكن التراجع عن ذلك.',
    'Preview unavailable': 'المعاينة غير متاحة',
    'Live preview unavailable': 'المعاينة المباشرة غير متاحة',
    'Image preview not available': 'معاينة الصورة غير متاحة',
    'A new version is available.': 'يتوفر إصدار جديد.',
    'Thanks for the feedback': 'شكراً لملاحظاتك',
    'Your connection is not private': 'اتصالك غير خاص',

    // Comments & Feedback
    'Comment': 'تعليق',
    'Comments': 'التعليقات',
    'Add inline comment': 'إضافة تعليق سطري',
    'Edit comment': 'تعديل التعليق',
    'Delete comment': 'حذف التعليق',
    'Discard comment draft': 'تجاهل مسودة التعليق',
    'Reply in thread': 'الرد في السلسلة',
    'View comments': 'عرض التعليقات',
    'Click to view or edit comment': 'اضغط لعرض أو تعديل التعليق',
    'Select text in the artifact to add a comment': 'حدد نصاً في المخرج لإضافة تعليق',
    'Rate call': 'تقييم المكالمة',
    'Good voice call': 'مكالمة صوتية جيدة',
    'Bad voice call': 'مكالمة صوتية سيئة',

    // Placeholders
    'Search conversations...': 'ابحث في المحادثات...',
    'Search for conversations...': 'ابحث عن المحادثات...',
    'Search settings...': 'ابحث في الإعدادات...',
    'Search for commands...': 'ابحث عن الأوامر...',
    'Search customizations...': 'ابحث في التخصيصات...',
    'Search file contents...': 'ابحث داخل الملفات...',
    'Search branches': 'ابحث في الفروع',
    'Search projects...': 'ابحث في المشاريع...',
    'Search sites...': 'ابحث في المواقع...',
    'Search connectors': 'ابحث في الموصلات',
    'Search MCP servers by name': 'ابحث عن خوادم MCP بالاسم',
    'Search by name or username': 'ابحث بالاسم أو اسم المستخدم',
    'Search flags': 'ابحث في العلامات',
    'Filter files...': 'تصفية الملفات...',
    'Filter resources...': 'تصفية الموارد...',
    'Filter rows...': 'تصفية الصفوف...',
    'Find': 'بحث',
    'Conversation name': 'اسم المحادثة',
    'Group name': 'اسم المجموعة',
    'New hook name': 'اسم الخطاف الجديد',
    'Write a comment...': 'اكتب تعليقاً...',
    'Type your own answer': 'اكتب إجابتك...',
    'Untitled': 'بدون عنوان',
    '(empty)': '(فارغ)',
    'Enter device name...': 'أدخل اسم الجهاز...',
    'Enter project name...': 'أدخل اسم المشروع...',
    'Enter authorization code...': 'أدخل رمز التفويض...',
    'Enter tool name or server...': 'أدخل اسم الأداة أو الخادم...',
    'Enter a URL (e.g. http://localhost:8080)': 'أدخل رابطاً (مثل http://localhost:8080)',
    'Paste code': 'لصق الرمز',
    'Paste auth code': 'لصق رمز المصادقة',
    'Paste authorization code': 'لصق رمز التفويض',
    'Select an option...': 'اختر خياراً...',
    'Select...': 'اختر...',
    'Select Chrome profile': 'اختر ملف Chrome الشخصي',
    'Select or enter a workspace URI': 'اختر أو أدخل مسار مساحة العمل',
    'Prompt to run when triggered...': 'المطالبة المطلوب تنفيذها عند التفعيل...',
    '(Optional) Tell us more or type your reason...': '(اختياري) أخبرنا المزيد أو اكتب السبب...',
    'Please list the steps to reproduce the issue': 'يرجى ذكر خطوات إعادة إنتاج المشكلة',
    'Ask anything...': 'اسأل عن أي شيء...',

    // Key settings descriptions
    'Add your Google AI Studio key to use Gemini models at API pricing for chats on this computer.': 'أضف مفتاح Google AI Studio لاستخدام نماذج Gemini بتسعيرة API في محادثاتك.',
    'Configure agent execution, queued message delivery, and permissions.': 'ضبط تنفيذ الوكيل، وتسليم الرسائل المنتظرة، والأذونات.',
    'Configure built-in browser, link opening, and browser subagent preferences.': 'ضبط المتصفح المدمج، وفتح الروابط، وتفضيلات وكيل المتصفح.',
    'Configure external tools via Model Context Protocol.': 'ضبط الأدوات الخارجية عبر بروتوكول سياق النموذج (MCP).',
    'Configure the agent\'s visual theme and display preferences.': 'ضبط المظهر المرئي وتفضيلات العرض للوكيل.',
    'Configure workspace-specific permissions, resources, and customizations.': 'ضبط أذونات وموارد وتخصيصات مساحة العمل الحالية.',
    'Controls whether terminal commands require your approval before running.': 'يتحكم في ما إذا كانت أوامر الطرفية تتطلب موافقتك قبل التشغيل.',
    'Automatically decide if commands run.': 'يقرر تلقائياً تشغيل الأوامر.',
    'Every command requires approval.': 'كل أمر يتطلب موافقتك.',
    'Ask before sensitive operations.': 'السؤال قبل العمليات الحساسة.',
    'Optimize the interface and terminal output for screen readers.': 'تحسين الواجهة ومخرجات الطرفية لقارئات الشاشة.',
    'Send messages with the keyboard\'s Enter key instead of starting a new line.': 'إرسال الرسائل بمفتاح Enter بدلاً من بدء سطر جديد.',
    'Show system notifications when your action is needed or the agent finishes.': 'عرض إشعارات النظام عند الحاجة لإجراء منك أو عند انتهاء الوكيل.',
    'Play a sound when your action is needed or the agent finishes.': 'تشغيل صوت تنبيه عند الحاجة لإجراء منك أو عند انتهاء الوكيل.',
    'Manage your notification preferences.': 'إدارة تفضيلات الإشعارات.',
    'Manage your model quota and credits.': 'إدارة حصة النماذج والرصيد.',
    'Manage your plan, credentials, and general preferences.': 'إدارة خطتك وبيانات الاعتماد والتفضيلات العامة.',
    'Send feedback or report a problem.': 'إرسال ملاحظات أو الإبلاغ عن مشكلة.',
    'Work with local agents from another device.': 'العمل مع الوكلاء المحليين من جهاز آخر.',
    'Only stored on your machine.': 'يُحفظ على جهازك فقط.',
    'Saved securely. Secret values are hidden after saving.': 'تم الحفظ بأمان. تُخفى القيم السرية بعد الحفظ.',
  };

  const MAP_LOWER = Object.create(null);
  for (const [k, v] of Object.entries(MAP)) {
    MAP_LOWER[k.toLowerCase()] = v;
  }

  // 3. Dynamic UI Pattern Rules
  const PATTERNS = [
    [/^(\d+)\s+files?$/i, (_, n) => n === '1' ? 'ملف واحد' : `${n} ملفات`],
    [/^(\d+)\s+turns?$/i, (_, n) => n === '1' ? 'جولة واحدة' : `${n} جولات`],
    [/^(\d+)\s+steps?$/i, (_, n) => n === '1' ? 'خطوة واحدة' : `${n} خطوات`],
    [/^(\d+)\s+agents?$/i, (_, n) => n === '1' ? 'وكيل واحد' : `${n} وكلاء`],
    [/^(\d+)\s+accounts?$/i, (_, n) => n === '1' ? 'حساب واحد' : `${n} حسابات`],
    [/^(\d+)\s+comments?$/i, (_, n) => n === '1' ? 'تعليق واحد' : `${n} تعليقات`],
    [/^(\d+)\s+matches?$/i, (_, n) => n === '1' ? 'نتيجة واحدة' : `${n} نتائج`],
    [/^(\d+)\s+selected$/i, (_, n) => `${n} محدد`],
    [/^(\d+)\s+waiting on you$/i, (_, n) => `${n} بانتظارك`],
    [/^just now$/i, () => 'الآن'],
    [/^(\d+)\s*s\s+ago$/i, (_, n) => `منذ ${n} ث`],
    [/^(\d+)\s*m\s+ago$/i, (_, n) => `منذ ${n} د`],
    [/^(\d+)\s*h\s+ago$/i, (_, n) => `منذ ${n} س`],
    [/^(\d+)\s*d\s+ago$/i, (_, n) => `منذ ${n} ي`],
    [/^Loading\s+(.+)\.\.\.$/i, (_, x) => `جارٍ تحميل ${MAP_LOWER[x.toLowerCase()] || x}...`],
    [/^Restart\s+(.+)$/i, (_, x) => `إعادة تشغيل ${x}`],
    [/^Run\s+(.+)$/i, (_, x) => `تشغيل ${x}`],
    [/^View\s+(.+)$/i, (_, x) => `عرض ${MAP_LOWER[x.toLowerCase()] || x}`],
    [/^Configure\s+(.+)$/i, (_, x) => `إعداد ${MAP_LOWER[x.toLowerCase()] || x}`],
    [/^Forked from\s+(.+)$/i, (_, x) => `مفرّع من ${x}`],
    [/^Switch environment\s*\((.+)\)$/i, (_, x) => `تبديل البيئة (${x})`],
    [/^Resume\s+(\d+)\s+comment\s+drafts?$/i, (_, n) => `استئناف ${n} مسودة تعليق`],
  ];

  const SKIP_TAGS = new Set([
    'PRE', 'CODE', 'KBD', 'SAMP', 'VAR', 'SCRIPT', 'STYLE', 'NOSCRIPT', 'SVG', 'TEXTAREA', 'INPUT'
  ]);

  function isProtectedElement(el) {
    if (!el || el.nodeType !== 1) return false;
    if (SKIP_TAGS.has(el.tagName)) return true;
    if (el.isContentEditable) return true;
    if (el.dataset && (el.dataset.agyA11yMerged === '1' || el.dataset.agyI18nSkip === '1')) return true;
    if (el.closest && el.closest('pre, code, kbd, samp, .monaco-editor, .xterm, [contenteditable="true"], [data-agy-a11y-merged="1"]')) {
      return true;
    }
    return false;
  }

  function translateString(raw) {
    if (!raw || typeof raw !== 'string') return null;
    const trimmed = raw.trim();
    if (!trimmed || trimmed.length > 260) return null;
    if (/[\u0600-\u06FF]/.test(trimmed)) return null;
    if (/^(https?:\/\/|\/|~\/|[A-Za-z]:\\)/.test(trimmed)) return null;

    let translated = MAP[trimmed] || MAP_LOWER[trimmed.toLowerCase()] || null;
    if (!translated) {
      for (const [re, fn] of PATTERNS) {
        const m = trimmed.match(re);
        if (m) {
          translated = fn(...m);
          break;
        }
      }
    }
    if (!translated) return null;
    const lead = raw.match(/^\s*/)[0];
    const trail = raw.match(/\s*$/)[0];
    return lead + translated + trail;
  }

  function translateAttributes(el) {
    if (!el || el.nodeType !== 1) return;
    if (el.closest && el.closest('.monaco-editor, .xterm')) return;
    for (const attr of ['aria-label', 'placeholder', 'title']) {
      if (!el.hasAttribute(attr)) continue;
      const cur = el.getAttribute(attr);
      const next = translateString(cur);
      if (next && next !== cur) {
        el.setAttribute(attr, next);
      }
    }
  }

  function translateTree(root) {
    if (!root) return;
    if (root.nodeType === 1) {
      translateAttributes(root);
      if (isProtectedElement(root)) return;
      const walker = document.createTreeWalker(root, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT, null);
      let node;
      while ((node = walker.nextNode())) {
        if (node.nodeType === 1) {
          translateAttributes(node);
        } else if (node.nodeType === 3) {
          const parent = node.parentElement;
          if (!parent || isProtectedElement(parent)) continue;
          const next = translateString(node.nodeValue);
          if (next && next !== node.nodeValue) {
            node.nodeValue = next;
          }
        }
      }
    } else if (root.nodeType === 3) {
      const parent = root.parentElement;
      if (!parent || isProtectedElement(parent)) return;
      const next = translateString(root.nodeValue);
      if (next && next !== root.nodeValue) {
        root.nodeValue = next;
      }
    }
  }

  let isApplying = false;
  let scheduled = false;
  const dirtyNodes = new Set();

  function flush() {
    scheduled = false;
    if (isApplying) return;
    isApplying = true;
    try {
      ensureStyles();
      if (dirtyNodes.size === 0) {
        translateTree(document.body || document.documentElement);
      } else {
        for (const n of dirtyNodes) {
          if (n.isConnected) translateTree(n);
        }
        dirtyNodes.clear();
      }
    } finally {
      isApplying = false;
    }
  }

  function scheduleFlush(target) {
    if (target) dirtyNodes.add(target);
    if (scheduled) return;
    scheduled = true;
    setTimeout(flush, 30);
  }

  // Initial pass
  ensureStyles();
  translateTree(document.body || document.documentElement);

  const observer = new MutationObserver((mutations) => {
    if (isApplying) return;
    for (const m of mutations) {
      if (m.type === 'characterData') {
        scheduleFlush(m.target);
      } else if (m.type === 'attributes') {
        scheduleFlush(m.target);
      } else if (m.type === 'childList') {
        for (const added of m.addedNodes) {
          if (added.nodeType === 1 || added.nodeType === 3) {
            scheduleFlush(added);
          }
        }
      }
    }
  });

  observer.observe(document.documentElement, {
    childList: true,
    subtree: true,
    characterData: true,
    attributes: true,
    attributeFilter: ['aria-label', 'placeholder', 'title']
  });

  window.__agyI18nArObserver = observer;
  return 'ok';
})();
