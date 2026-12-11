# Bebek Kulağı – Android çekirdeği (Kotlin, ek kütüphane yok)

## Kurulum
1. Android Studio → New Project → **Empty Activity (Compose)**, paket adı `com.bebekizle`, **minSdk 30**, targetSdk 35.
2. Bu klasördeki 4 `.kt` dosyasını `app/src/main/java/com/bebekizle/` içine kopyalayın (şablonun MainActivity'sinin üzerine yazın).
3. `AndroidManifest.xml`'e aşağıdaki satırları ekleyin (şablondaki `<activity>`'yi aşağıdakiyle değiştirin).
4. İsteğe bağlı: `res/raw/bebek_alarm.ogg` koyarsanız alarm o sesle çalar (yoksa sistem alarmı).
5. İki telefona da kurun. Biri "Bebeğin yanında", diğeri "Bende" seçilir. İzinleri verin (bildirim, mikrofon, tam ekran, pil kısıtı yok).

```xml
<uses-permission android:name="android.permission.RECORD_AUDIO"/>
<uses-permission android:name="android.permission.INTERNET"/>
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE"/>
<uses-permission android:name="android.permission.CHANGE_WIFI_STATE"/>
<uses-permission android:name="android.permission.CHANGE_WIFI_MULTICAST_STATE"/>
<uses-permission android:name="android.permission.WAKE_LOCK"/>
<uses-permission android:name="android.permission.VIBRATE"/>
<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>
<uses-permission android:name="android.permission.USE_FULL_SCREEN_INTENT"/>
<uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"/>
<uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE"/>
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE"/>

<!-- <application> içine -->
<activity android:name=".MainActivity" android:exported="true" android:launchMode="singleTop"
    android:showWhenLocked="true" android:turnScreenOn="true">
    <intent-filter>
        <action android:name="android.intent.action.MAIN"/>
        <category android:name="android.intent.category.LAUNCHER"/>
    </intent-filter>
</activity>
<service android:name=".BabyService" android:exported="false" android:foregroundServiceType="microphone"/>
<service android:name=".ParentService" android:exported="false" android:foregroundServiceType="connectedDevice"/>
```

## Nasıl çalışır
- **Bebek telefonu:** ses çalmaz (sessiz kanal). Mikrofonu dinler, 1 sn'lik pencerelerde ağlama olasılığı hesaplar, `47474` portunda ebeveyne bildirir, mDNS ile kendini duyurur.
- **Ebeveyn telefonu:** bebek telefonunu bulur (mDNS → son IP → hotspot geçidi), 2 sn'de bir kalp atışı bekler. **Ağlama, bağlantı kopması (12 sn) ve mikrofonun susması** aynı şekilde kilit ekranında tam ekran + alarm kanalından döngülü yüksek sesli alarm üretir.
- **Öğrenme:** bildirimdeki "✅ Ağlıyor / ❌ Yanlış alarm" düğmeleri bebek telefonundaki modeli bu bebeğe göre günceller ve kalıcı saklar.

## Dürüst notlar
- Bu ortamda derlenip gerçek cihazda denenmedi; ilk derlemede küçük düzeltmeler çıkabilir.
- Ağlama algılama elle ayarlı bir başlangıç modelidir; gerçek bebek sesiyle eşik/ağırlık ayarı gerekir.
- Android 17'yi hedeflerseniz yerel ağ için ek `ACCESS_LOCAL_NETWORK` çalışma zamanı izni gerekebilir (doğrulamadım); targetSdk 35 ile başlayın.

## YAMNet + bebeğe özel profil (önerilir)
1. `app/build.gradle.kts` → `implementation("org.tensorflow:tensorflow-lite:2.16.1")`, ve `Yamnet.kt` dosyasını kopyalayın.
2. YAMNet `.tflite` modelini (Kaggle / TF Hub, "classification" sürümü) `app/src/main/assets/yamnet.tflite` olarak koyun. Dosya yoksa uygulama otomatik DSP dedektörüne düşer.
3. Kod, çıkış tensörlerini boyutuna göre bulur (521 = sınıf skorları, 1024 = embedding). İndirdiğiniz sürümde 1024'lük çıkış yoksa ağlama algılama çalışır ama kişiselleştirme (profil) devre dışı kalır; embedding veren sürümü kullanın.
4. Ağlama sınıfları: 19 Crying/sobbing, 20 Baby cry, 21 Whimper (yamnet_class_map.csv ile doğrulayın).
5. Kişiselleştirme: "✅ Ağlıyor" → pozitif prototip, "❌ Yanlış alarm" → negatif prototip (embedding ortalaması, cihazda saklanır). Yalnızca negatife çok benzeyen sesler bastırılır; eşikler (0.4 / 0.85) gerçek ses ile ayarlanmalıdır.
6. Yeni: şarj %15'in altına inerse ebeveyne önleyici alarm gider.
