# Fuji Studio — Fujifilm Recipe Studio App

Modern, açık/karanlık temalı, çoklu Fujifilm kamera destekli Android (Kotlin + Jetpack Compose) film simülasyonu ve özel tarif (Custom Setting C1–C7) yönetim uygulaması.

## Özellikler

- **Doğrudan Bluetooth LE (BLE) Kamera Bağlantısı:**
  - Fujifilm Secure BLE el sıkışma, otomatik yeniden bağlanma ve hatırlanan kamera desteği.
  - Kamera üzerindeki **C1–C7** özel slotlarını doğrudan okuma, fark önizlemesi (Diff) ile tek dokunuşla yazma ve yedekleme/geri yükleme.
- **Global Çoklu Fujifilm Model Desteği:**
  - **Bluetooth LE (BLE) Yedekleme & Tarif Yazma:** `X-T5`, `X100VI`, `X100V`, `X-H2`, `X-H2S`, `X-T50`, `X-S20`, `X-S10`, `X-E5`, `X-E4`, `X-M5`, `X-T4`, `X-T30 III`, `X-Pro3`, `GFX100RF`, `GFX100S II`, `GFX100 II`.
  - **USB-C OTG (PTP) & Wi-Fi (PTP/IP):** Yukarıdaki modellere ek olarak PTP uyumlu diğer Fujifilm gövdeleri (`X-T3`, `X-T30`, `X-T30 II`, `X-E3`, `X-H1` vb.).
- **Analog Kadran Hissi Veren Tarif Editörü:**
  - Film Simülasyonu (Provia, Classic Chrome, Classic Neg, Nostalgic Neg, Reala Ace, Acros, Eterna vb.), Grain, Color Chrome / FX Blue, Smooth Skin, Dynamic Range / D-Range Priority, Highlight/Shadow Tone, Color, Sharpness, High ISO NR, Clarity.
  - İki boyutlu dokunmatik **Beyaz Dengesi Kaydırma (WB Shift R / B)** eksen grafiği ve simetrik ince ayar kontrolleri.
- **Klasörler, İçe Aktarma ve Paylaşım:**
  - **C1–C7 Tarif Klasörleri:** 7 slotluk setleri tek tıkla kameraya yükleme veya kameradan klasör olarak kaydetme.
  - **Metinden İçe Aktarma:** FujiXWeekly veya düz metin tariflerini otomatik ayrıştırma.
  - **Fotoğraftan (EXIF MakerNote) İçe Aktarma:** Fujifilm JPEG/RAF fotoğraflarından tarif parametrelerini otomatik okuma.
  - **Paylaşım Kartı:** 1080×1350 yüksek çözünürlüklü PNG tarif kartı oluşturma ve paylaşma.
- **Karanlık / Açık / Sistem Teması:**
  - Ayarlar ekranından anında değiştirilebilen Karanlık Oda (Dark), Açık (Light) ve Sistem temaları.
- **Uzaktan Kamera Kontrolü ("Kumanda" Sekmesi):**
  - **Canlı İzleme (Live View):** USB-C PTP, Wi-Fi PTP/IP ve Demo Kamera üzerinden 3:2 canlı MJPEG vizör, açılıp kapanabilen 3×3 kılavuz ızgarası, canlı FPS ve pozlama HUD çubuğu.
  - **Manuel Pozlama & Canlı Film Simülasyonu:** Enstantane, Diyafram, ISO, Pozlama Telafisi (EV) ve canlı Film Simülasyonu kontrolü.
  - **Deklanşör, AF, Bulb & Timelapse:** Bluetooth LE (BLE), USB-C ve Wi-Fi üzerinden uzaktan fotoğraf çekimi, yarım basma AF netleme, Bulb uzun pozlama (canlı sayaç), 2/5/10 sn zamanlayıcı ve özelleştirilebilir Timelapse/Intervalometer.
- **Hazır Tarif Kütüphanesi & Demo Modu:**
  - Küratörlü klasik film tarifleri ve kamerasız test için dahili Demo kamera modu.

## Teknoloji Yığını

- **Dil:** Kotlin
- **Arayüz:** Jetpack Compose + Material 3
- **Veritabanı:** Room (KSP)
- **Asenkron İşlemler:** Kotlin Coroutines & StateFlow
- **Kamera İletişimi:** Android BluetoothGatt (BLE), USB Host API (PTP), Wi-Fi Socket (PTP/IP)

## Kurulum ve Derleme

Projeyi Android Studio ile açın veya komut satırından derleyin:

```bash
./gradlew testDebugUnitTest assembleDebug
```

Derlenen debug APK dosyası `app/build/outputs/apk/debug/app-debug.apk` yolunda oluşturulur.

## Lisans

Bu proje kişisel/açık kaynak geliştirme amaçlıdır. Fujifilm markası ve film simülasyonu isimleri FUJIFILM Corporation'ın ticari markalarıdır.
