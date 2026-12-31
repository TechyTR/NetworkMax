# NetworkMax

Android uygulamalarının ağ trafiğini DSCP ile etiketleyerek öncelik seviyesini
ayarlayan, root (veya Shizuku) tabanlı bir araç.

**Paket adı:** `com.nevruz.networkmax`
**Hedef:** Android 17 (API 37), One UI 9, Galaxy S25+

## Özellikler

- Genel (sistem geneli) öncelik seviyesi seçimi
- Uygulama başına ayrı öncelik seviyesi
- Root (`su`) veya Shizuku üzerinden çalıştırma seçeneği
- Açılışta ayarları otomatik yeniden uygulama (`BOOT_COMPLETED`)
- miuix tabanlı arayüz, adaptive icon

## Gereksinimler

- Root erişimi (örn. KernelSU tabanlı geçici root) **veya** kurulu ve
  başlatılmış bir [Shizuku](https://shizuku.rikka.app/) servisi
- Android Studio (güncel sürüm), JDK 17

## Derleme

```bash
./gradlew assembleDebug
```

veya Android Studio'da projeyi açıp **Build > Build APK(s)**.

> Not: `gradlew` / `gradlew.bat` betikleri ve `gradle-wrapper.jar` depoda
> yoktur; Android Studio'da **File > Sync Project with Gradle Files**
> dediğinizde otomatik oluşturulur.

## Nasıl çalışır

Uygulama, `iptables`/`ip6tables` mangle tablosunda `NETMAX` adlı bir zincir
oluşturur ve seçtiğiniz seviyeye göre paketlere DSCP değeri yazar
(`DSCP --set-dscp`). Uygulama bazlı kurallar `owner --uid-owner` eşleşmesiyle
yapılır.

## Sınırlamalar

- DSCP etiketleme yalnızca ağ bu etiketi *önemseyen* bir cihazdan (ör. WMM
  destekli bir Wi-Fi yönlendirici) geçerken fark yaratır.
- Mobil veride operatörler genelde bu etiketi sınırda sıfırlar/yok sayar;
  gerçek bir öncelik artışı operatörün sunduğu ayrı bir hizmete (5G network
  slicing) bağlıdır.
- Geçici root kullanıyorsanız her yeniden başlatmada root'u yeniden
  etkinleştirmeniz, ardından uygulamadaki anahtarı bir kez değiştirmeniz
  gerekir.

## Lisans

[MIT](LICENSE) — by Nevruz
