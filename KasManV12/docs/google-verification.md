# توثيق التطبيق عند جوجل

بدون التوثيق يظهر للمدير تحذير «لم تتحقق Google من هذا التطبيق»، ولا يستطيع الربط أكثر من 100 حساب. الموزع والعميل لا يدخلان بحساب جوجل، فلا يخصهما هذا.

## الخطوات
كلها من Google Cloud Console على المشروع المركزي، بحساب مالكه.

1. **الصفحتان منشورتان** على Firebase Hosting في المشروع المركزي:
   - الرئيسية: `https://kasman-st7-accounting.web.app/`
   - الخصوصية: `https://kasman-st7-accounting.web.app/privacy.html`
   - بعد أي تعديل في `docs/site` نفّذ من مجلد `docs/`: `firebase deploy --only hosting --project kasman-st7-accounting`
2. **أثبت ملكية الموقع** في Google Search Console بالحساب نفسه.
3. **Google Auth Platform ← Branding**: اسم التطبيق `KasMan Pro`، والشعار، وبريد الدعم، ورابط الصفحة الرئيسية، ورابط سياسة الخصوصية، والنطاق `kasman-st7-accounting.web.app` في Authorized domains.
4. **Audience ← Publish app** حتى تصبح الحالة In production.
5. **Data access**: يبقى فيه إذن واحد فقط، `https://www.googleapis.com/auth/cloud-platform`. الصق التبرير أدناه.
6. **صوّر الفيديو** حسب القائمة أدناه وارفعه على YouTube بوضع Unlisted، وضع رابطه.
7. **Verification Center ← Submit for verification**. تصل أسئلة جوجل على البريد، والرد عليها ضروري لتكتمل المراجعة.

## تبرير الإذن (يُلصق كما هو)
> KasMan Pro is used by owners of small MikroTik Wi-Fi networks. Each owner's accounting data must live in the owner's own Google account, not on the developer's servers. When the owner taps "Link with Google", the app uses this scope, on the device only, to: (1) create a Google Cloud project named kasman-net-* in the owner's account, or find the one it created before (Cloud Resource Manager API); (2) add Firebase to it and register the Android app (Firebase Management API); (3) enable the Identity Toolkit and Firestore APIs (Service Usage API) and turn on password sign-in; (4) create the Firestore database; (5) publish the Firestore security rules (Firebase Rules API); (6) read the app's Firebase config.
>
> Narrower scopes are not sufficient: the firebase scope does not cover creating a Cloud project or enabling services, and cloud-platform is the scope accepted by all of these APIs. The app only touches the project it created. The access token is kept in memory during linking, is never stored, and is never sent to the developer or a third party.

## فيديو العرض
اجعل لغة الهاتف وحساب جوجل الإنجليزية، وصوّر الشاشة دون قطع:

1. افتح تطبيق المدير، ثم المحاسبة، ثم «إنشاء شبكة أو استعادتها بحساب جوجل».
2. اضغط «الربط بحساب جوجل» واختر الحساب.
3. توقف عند شاشة الموافقة حتى يظهر اسم KasMan Pro والإذن المطلوب، ثم وافق.
4. أظهر خطوات الإنشاء حتى تكتمل.
5. افتح Firebase Console في المتصفح بالحساب نفسه وأظهر المشروع `kasman-net-…` وقاعدة Firestore فيه.
6. ارجع إلى التطبيق وأنشئ حساب المدير، ثم أظهر الحساب في قاعدة البيانات.
7. أظهر صفحة Clients في Google Cloud وفيها رقم عميل أندرويد (Client ID).

لا تُظهر كلمات المرور ولا بيانات عملاء حقيقيين.

## رسالة جوجل 29 ديسمبر 2026
قائمة آلية تطلب رداً على البريد نفسه. البند الذي لا نحققه: **نطاق خاص بنا**. جوجل ترفض صراحة روابط Firebase Hosting الافتراضية (`web.app`) وتطلب إثبات النطاق بسجل DNS TXT (نوع Domain) من حساب مالك المشروع.

1. شراء نطاق، بلا اسم أي منتج من جوجل فيه.
2. ربطه بـ Firebase Hosting في المشروع المركزي، ونشر `docs/site`.
3. Search Console ← Domain property ← سجل TXT، بحساب مالك المشروع.
4. Branding: الصفحة الرئيسية والخصوصية وAuthorized domains بالنطاق الجديد، ثم Verify branding وPublish branding.
5. إضافة ملف الترجمة الإنجليزية للفيديو في YouTube.
6. الرد على البريد بالنص التالي بعد وضع النطاق بدل DOMAIN.

> Hello,
>
> We completed the self-audit for project kasman-st7-accounting (224953971972) and made these updates:
>
> 1. Domain: the homepage and privacy policy moved from the Firebase default URL to our own domain: https://DOMAIN/ and https://DOMAIN/privacy.html. DOMAIN is verified in Search Console as a Domain property (DNS TXT) by the project owner account and is listed under Authorized domains.
> 2. Privacy policy: added data protection, retention and third-party sharing details. It includes the Limited Use statement.
> 3. Demo video: added English subtitles. The consent screen is shown in English with the requested scope.
>
> Scope: we request only https://www.googleapis.com/auth/cloud-platform. The app uses it once, when a network owner links their Google account, to create a Firebase project in the owner's own account, enable sign-in and Firestore, publish security rules and read the project's configuration. Narrower scopes do not cover creating a project and enabling services. The token is kept in memory only.
>
> Testing: no login or payment is needed to reach the Google consent screen. Open the KasMan Pro manager app, tap Accounting, then "Create or restore a network with a Google account", then "Link with a Google account". The language can be changed to English with the globe button on the home screen. We can send the APK on request.
>
> The app does not use AI/ML with Google user data.
>
> Thank you.
