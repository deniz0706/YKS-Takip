# YKS Takip 4.0 — Güncel Mimari Envanter

> Son gözden geçirme: 24 Aralık 2026. Referans: `main` commit `e1c2b1e9294b222b3910b9756714e9afe60d290a`.
>
> Bu belge teknoloji seçimini kilitlemez ve yeniden yazım başlatmaz. Amaç, güncel kod tabanını doğru tarif etmek ve veri/iş mantığını koruyarak ilerlemek.

## Değişmez ürün ve geçiş ilkeleri

- Android ilk dağıtım hedefidir; iOS mimari hedef olarak desteklenir. Web sürümü bu çalışmanın kapsamında değildir.
- Uygulama ve kullanıcı arayüzü Türkçe kalır.
- Mevcut sınav kayıtları, çalışma geçmişi, öğrenme kayıtları, fotoğraflar, ayarlar ve yedekler kaybolamaz.
- TYT/AYT net hesabı, OBP davranışı, süre hesapları ve sıralama motoru karakterizasyon testleri ve açık onay olmadan değiştirilemez.
- Eski uygulama, yeni sürüm doğrulanana kadar çalışan referans ve geri dönüş noktasıdır.
- Bir branch'in CI başarısı, gerçek cihazda veri koruma veya imza uyumluluğu kanıtı değildir.

## Güncel modül ve teknoloji envanteri

| Modül | Mevcut sorumluluk / hedef |
|---|---|
| `:app` | Android uygulaması, mevcut ekranlar, Android yaşam döngüsü ve platforma özgü entegrasyonlar |
| `:domain` | Kotlin Multiplatform domain modelleri, repository sözleşmeleri ve use-case katmanı; Android/JVM/iOS hedefleri |
| `:core:domain` | Ortak sınav, net, analiz ve zaman hesaplama modelleri/kuralları; Android/JVM/iOS hedefleri |
| `:core:database` | SQLDelight 2.4.1 tabanlı ortak veri katmanı; Android, JVM ve iOS sürücüleri |
| `:composeApp` | Compose Multiplatform modülü; Android/JVM/iOS hedefleri ve ortak UI bileşenleri |

### Build araç zinciri (güncel main)

- Kotlin Gradle plugin ailesi: 2.3.10 (Android, Multiplatform, Compose compiler ve Serialization).
- Android Gradle Plugin: 8.10.1.
- Android CI Gradle sürümü: 8.11.1; Java: 17.
- Android SDK: compileSdk 35, targetSdk 35, minSdk 26.
- Uygulama kimliği: `com.deniz0706.ykstakip` (değiştirilemez).
- CI sürüm kimliği: `versionCode = 1000 + GITHUB_RUN_NUMBER`; sürüm adı 2.0 branch'i dışında `4.0.<run_number>`. Yerel sürüm adı `4.0-dev`.

**Uyumluluk notu:** Kotlin 2.5.0 yükseltmesi mevcut Gradle 8.11.1 ile doğrudan uyumlu değildir; Kotlin 2.5.0 için minimum Gradle 8.14 gerekir. Bu yükseltme, Kotlin plugin ailesi ve AGP/KMP entegrasyonu birlikte planlanmadan yapılmamalıdır.

## Paylaşılan kodun gerçek kapsamı

- `:domain`, `:core:domain` ve `:core:database` için iOS hedefleri tanımlıdır.
- `:composeApp` Android, JVM ve iOS framework hedeflerini tanımlar. Common UI kaynaklarında `YksTakipApp` ve `SharedExamTrendCard` bulunur.
- Bu, tüm Android ekranlarının iOS'a taşındığı veya App Store'a dağıtılabilir bir iOS uygulamasının hazır olduğu anlamına gelmez. Native iOS uygulama kabuğu, uçtan uca özellik paritesi, gerçek iOS cihaz testi ve yayın süreci ayrıca doğrulanmalıdır.
- Android ana ekran/navigation ve uygulama akışları hâlâ `:app` modülündedir. Ortak Compose modülü şu an tam uygulama yerine sınırlı bir paylaşılan UI dilimidir.

## Veri katmanı ve migrasyon durumu

- Ortak `:core:database` modülü SQLDelight 2.4.1 ve platform sürücülerini içerir.
- Android `:app` modülünde eski SQLDelight 1.5.5 plugin/runtime bağımlılıkları da bulunur. İki veri katmanı sürümünü tek ve tamamlanmış bir migrasyon gibi sunmamak gerekir.
- Android uygulamasında SharedPreferences/JSON kullanan eski ayar, öğrenme, plan, çalışma ve yedekleme akışları hâlâ vardır. Android'e özgü repository ve backup sınıfları `:app` içinde yaşamaya devam eder.
- Öğrenme fotoğraflarının sahipliği ve eski JSON biçimleri migrasyon açısından kritik. Yeni veritabanının varlığı, tüm eski verilerin taşındığı veya tüm yedeklerin fotoğrafları kapsadığı anlamına gelmez.
- Legacy verinin açılışta taşınması için PR #130 açık ve merge edilmemiştir. Bu nedenle güncel `main` için “legacy migrasyon tamamlandı” denemez.
- Kullanıcı verisini bozuk JSON karşısında boş listeyle değiştirerek kaydetmek yasaktır. Okunamayan ham veri korunmalı, yazma açıkça başarısız olmalı ve tekrar deneme yolu bulunmalıdır.

## Kritik iş mantığı ve korunan alanlar

- Ortak domain katmanında sınav, net, ders analitiği, çalışma günü ve zaman hesapları için KMP kaynakları vardır.
- Android sıralama tahmincisi `:app` içindedir. Güncel main'de TYT ve SAY AYT tahmini bulunur; EA/SÖZ tahminleri PR #92'de deneysel olarak geliştirilmektedir ve henüz main'e alınmış, tarihsel profil verileriyle kalibre edilmiş özellik değildir.
- OBP ve önceki yıl yerleşme etkisi korunmalıdır. Yeni katsayı veya sıralama modeli değişikliği, tarihsel resmî örneklerle düşük/orta/yüksek profil doğrulaması olmadan kalibre kabul edilmemelidir.
- Sınav oturumu, günlük soru toplamı, ders süreleri, çalışma geçmişi ve yedekler arasında tutarlılık gerekir. PR #99/#121 ve bağlı veri bütünlüğü işleri henüz main'e merge edilmemiştir.
- AI istemcisi Android uygulamasında platforma özgü servis olarak bulunur. Sağlayıcı anahtarı, kişisel veri gönderimi, açık rıza, kota ve iptal davranışı ayrı güvenlik/ürün işleri olarak ele alınmalıdır.

## CI, imzalama ve yayın durumu

- Android CI JVM/KMP testlerini, Android unit testlerini ve debug APK derlemesini çalıştırır. Ayrı workflow'larda iOS hedef derlemesi ve Android emulator instrumentation testleri de doğrulanır.
- CI/emülatör başarısı fiziksel tablette install-over-update, mevcut verinin korunması, widget davranışı, cold-start veya process-death retry testinin yerine geçmez.
- Güncel main'deki debug/preview imza parmak izi, cihazda kurulu APK'nın sertifikasını kanıtlamaz. Kurulu APK'nın sertifikası ayrıca doğrulanmadan debug APK mevcut uygulamanın üzerine yüklenmemelidir.
- Production imzalı AAB workflow'u PR #134'te açık taslak olarak bulunur; merge, mevcut Play upload keystore doğrulaması, güvenli Actions secret kurulumu ve gerçek AAB/Play Console kontrolü tamamlanmış değildir.
- Kullanıcının mevcut uygulaması kaldırılmamalı, uygulama verisi temizlenmemeli ve imza uyumluluğu bilinmeyen APK ile üzerine kurulum denenmemelidir.

## Teknoloji kararı ve güvenli dönüşüm planı

Teknoloji seçimi Flutter, Kotlin Multiplatform/Compose Multiplatform veya native ayrı istemciler arasında yalnızca küçük ama gerçek bir dikey dilimle karşılaştırılmalıdır. Mevcut KMP modülleri var diye tüm uygulamanın KMP'ye taşındığı varsayılmamalıdır.

1. **Envanter:** Modüller, ekranlar, repository'ler, preference anahtarları, JSON şemaları, SQLDelight şemaları, fotoğraf dosyaları, yedekler ve CI.
2. **Karakterizasyon:** Net, OBP, süre, sıralama, günlük soru sayısı ve veri migrasyonu için sabit test vektörleri.
3. **Platform spike:** Aynı ekran/veri akışını Android ve gerçek iOS build hedefinde doğrula; iOS uygulama kabuğu ve dağıtım yolunu ayrıca kanıtla.
4. **Veri geçişi:** JSON/SharedPreferences, eski SQLDelight ve fotoğraf dosyalarından yeni şemaya tekrar çalıştırılabilir, doğrulamalı ve hata halinde veri koruyan migrasyon.
5. **Dikey dilimler:** Her özelliği uçtan uca taşı; eski ve yeni çıktıları karşılaştır; fiziksel cihazda test et.
6. **Yayın:** İmza, sürüm numarası, yedekleme/geri yükleme ve mağaza kontrolleri doğrulanmadan eski uygulamayı emekliye ayırma.

## Açık envanter işleri

- [x] Güncel Gradle modülleri ve plugin sürümleri doğrulandı.
- [x] KMP/iOS target tanımları ile ortak Compose kaynakları doğrulandı.
- [x] Yeni SQLDelight 2.4.1 katmanı ile Android'deki eski 1.5.5 bağımlılıkları ayrıştırıldı.
- [x] CI Gradle 8.11.1 ve Kotlin 2.5.0 minimum Gradle 8.14 uyumluluk engeli kaydedildi.
- [ ] Tüm SharedPreferences dosya adlarını/anahtarlarını ve JSON şemalarını çıkar.
- [ ] Her veri türü için yedekleme kapsamını, fotoğraf sahipliğini ve geri yükleme davranışını doğrula.
- [ ] Legacy JSON → SQLDelight migrasyonunu fiziksel cihazda ve process-death senaryosunda doğrula.
- [ ] Android ekranlarının ortak Compose/iOS paritesini ekran bazında ölç.
- [ ] iOS native app kabuğu, gerçek cihaz testi ve dağıtım gereksinimlerini kanıtla.
- [ ] Sıralama motoru için tarihsel resmî giriş/çıkış karakterizasyon setini tamamla.
- [ ] Teknoloji kararını karşılaştırmalı prototip ve ADR ile kaydet.

## Güvenlik ve veri koruma notları

- API anahtarları, imzalama anahtarları, keystore dosyaları ve kişisel yedekler repoya eklenmez.
- Protected ranking/OBP/net/time logic, eski veri uyumluluğu ve kullanıcı kayıtları açık onay olmadan değiştirilmez.
- Bu envanter dokümanı uygulama kodunu veya kullanıcı verisini değiştirmez.
