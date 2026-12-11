# 🌟 Atel - Akıllı Bebek Telsizi

**Modern, sevimli ve akıllı bebek izleme uygulaması**

---

## ✨ Özellikler

### 🎨 Modern & Ödül Kazanan Tasarım
- **Sevimli Maskot**: Atel karakteri bebeğinizle birlikte yaşıyor
- **Smooth Animasyonlar**: Spring physics ve bounce efektleri
- **Sıcak Renkler**: Gece ve gündüz kullanıma uygun rahatlatıcı palet
- **3D Button Tasarımı**: Dokunsal geri bildirimli düğmeler
- **Canlı Gece Lambası**: Ses seviyesine göre büyüyen halkalar

### 🧠 Akıllı Ağlama Algılama
- **Çift Katmanlı Tespit**: DSP + YAMNet yapay zeka
- **Öğrenen Sistem**: Her geri bildirimle bebeğinizi daha iyi tanır
- **Yanlış Alarm Önleme**: Akıllı profil sistemi
- **Adaptif Hassasiyet**: 3 seviye (rahat, dengeli, hassas)

### 📱 Kolay Kurulum
- **12 Haneli Kod**: Telefonları anında eşleştirin
- **Wi-Fi Üzerinden**: İnternet bağlantısı gerekmez
- **Şifreli İletişim**: AES-256-GCM güvenliği
- **Otomatik Bağlantı**: Kesinti sonrası kendini toplar

### 🔋 7/24 Çalışma
- **Arka Plan Servisi**: Kapanmaz, her zaman hazır
- **Wake Lock**: Telefon uyumaz, Wi-Fi düşmez
- **Batarya Optimizasyonu**: Uzun pil ömrü
- **Açılış Başlatma**: Reboot sonrası otomatik devam

---

## 🚀 Kurulum

### Gereksinimler
- Android 11+ (API 30)
- 2 Android telefon (bebek + ebeveyn)
- Aynı Wi-Fi ağı

### Adımlar

1. **APK'yı yükleyin** (her iki telefona)

2. **Bebek Telefonu**:
   - "Bu telefon bebeğin yanında" seçin
   - 12 haneli kodu not edin
   - Başlat'a basın
   - Mikrofon iznini verin

3. **Ebeveyn Telefonu**:
   - "Bu telefon bende kalacak" seçin
   - Bebek telefonundaki kodu girin
   - Başlat'a basın
   - Bildirim ve tam ekran izinlerini verin

4. **Bağlantı**:
   - Atel otomatik olarak telefonları bulur
   - "Bağlı" mesajını görünce hazır! 🎉

---

## 🎯 Kullanım

### Bebek Modu
- Mikrofon sürekli dinler
- Ağlama algılandığında ebeveyn telefonuna bildirir
- Ses seviyesini gösterir
- Batarya durumunu paylaşır

### Ebeveyn Modu
- Bebek telefonunu izler
- Ağlama alarmı verir (ses + titreşim + tam ekran)
- Geri bildirim toplar (evet/hayır/sustur)
- Bağlantı durumunu gösterir

### Maskot Durumları
- 😴 **Uyuyor**: Servis durmuş
- 😊 **Sakin**: Dinliyor, her şey normal
- 🥳 **Mutlu**: Bağlı, ebeveyn online
- 😱 **Alarm**: Bebek ağlıyor!
- 😟 **Kayıp**: Bağlantı koptu

---

## 🧪 Teknik Detaylar

### Mimari
```
MainActivity (UI)
├── LampView (Görsel geri bildirim)
│   └── MascotView (Atel karakteri)
├── BabyService (Bebek telefonu)
│   ├── CryEngine (Karar motoru)
│   ├── CryDetector (DSP)
│   └── YamnetClassifier (AI)
└── ParentService (Ebeveyn telefonu)
    ├── SecureChannel (Şifreli iletişim)
    └── Alarm sistemi
```

### Ağlama Algılama
1. **DSP Dedektörü**: 
   - 16 kHz mono PCM
   - FFT + otokorelasyon
   - F0 tespiti (250-760 Hz)
   - Spektral analiz

2. **YAMNet AI**:
   - AudioSet sınıfları
   - Bebek ağlaması (19,20,21)
   - Embedding (1024-dim)
   - Profil öğrenme

3. **Karar Motoru**:
   - 3/5 pencere kuralı
   - Adaptif eşik
   - Geri bildirim öğrenimi

### Güvenlik
- **PBKDF2**: 100k iterasyon
- **AES-256-GCM**: Şifreli paketler
- **HMAC Challenge**: Karşılıklı doğrulama
- **Sequence Number**: Replay koruması

### Network
- **mDNS/Bonjour**: Cihaz keşfi
- **TCP Socket**: Güvenilir iletişim
- **Port**: 47474
- **Service**: _atel._tcp.

---

## 🎨 Tasarım DNA

### Renk Paleti
```kotlin
Sunshine:  #FFC93C → #FFE680 (Sıcak, enerjik)
Night:     #2D2A5A (Dinlendirici, güvenli)
Cream:     #FFF8EA (Yumuşak, temiz)
Lavender:  #C9C4F0 (Sakin, bebek dostu)
Pink:      #FF8FB8 (Oyuncu, sevimli)
Success:   #46D9A3 (Olumlu durum)
Alert:     #FF4D6D (Acil durum)
```

### Tipografi
- **Başlık**: Sans-serif Black, -0.02 tracking
- **Gövde**: Sans-serif Regular, 4dp line spacing
- **Kod**: Monospace, 0.1 tracking

### Animasyon Prensipleri
- **Spring Physics**: Overshoot interpolator
- **Entrance**: Fade + translate (300ms)
- **Touch**: Scale to 0.96 (100ms)
- **Pulse**: Scale 1.0 → 1.05 (500ms loop)
- **Shake**: Translation X oscillation (500ms)

---

## 📦 Bağımlılıklar

```kotlin
implementation("com.google.ai.edge.litert:litert:2.1.0")
implementation("androidx.core:core-ktx:1.15.0")
implementation("androidx.constraintlayout:constraintlayout:2.2.0")
implementation("com.google.android.material:material:1.12.0")
implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
```

---

## 🛠️ Geliştirme

### Build
```bash
./gradlew assembleDebug
```

### Test
```bash
./gradlew test
```

### APK Çıktısı
```bash
./gradlew assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```

---

## 📝 Lisans

Bu proje özel kullanım içindir. Ticari kullanım yasaktır.

---

## 🤝 Katkıda Bulunanlar

**Tasarım & Geliştirme**: Kiro AI + İnsan Uzman
**Mascot Design**: Atel karakteri özel olarak tasarlandı
**Audio Engine**: DSP + TensorFlow Lite

---

## 📞 Destek

Sorularınız için:
- 📧 Email: [destek email]
- 💬 Topluluk: [forum link]
- 📚 Dokümantasyon: [docs link]

---

## 🌟 Özellikler (Gelecek Sürümler)

- [ ] Uyku istatistikleri ve grafikler
- [ ] Çoklu bebek desteği
- [ ] Bulut senkronizasyonu
- [ ] Sesli ninni oynatma
- [ ] Video stream eklentisi
- [ ] Wear OS watch app
- [ ] Widget desteği

---

**Atel ile bebeğiniz güvende! 👶💤🌙**
