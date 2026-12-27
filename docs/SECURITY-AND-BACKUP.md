# Security and backup behavior

## AI provider credentials

The user's NVIDIA API key is encrypted with an AES-GCM key held by Android Keystore. That Keystore key is device-bound and is not portable through Android Auto Backup or device transfer.

The app therefore excludes only `ai_secret_store.xml` from both legacy full backup and Android 12+ cloud/device-transfer backup. Other app data remains eligible for the platform's normal backup behavior.

After restoring app data on a different device, the user must enter the provider API key again in Settings. The app does not silently copy or export the credential.

## Network transport

Cleartext HTTP traffic is disabled at the application manifest level. The NVIDIA client also requires an HTTPS base URL before making a request.

## AI Koç ve yedekler

Sohbet isteği için alıcı NVIDIA’dır. Amaç kullanıcının sorusuna yanıt üretmektir. Kullanıcı mesajı ve varsa seçilen soru fotoğrafı iletilir. Kullanıcı ayrıca onaylarsa son konuşma turları, hafıza özeti ve çalışma özeti de gönderilebilir. Çalışma özeti deneme netleri, OBP, hedefler, konu etiketleri, öğrenme durumu, süreler ve plan içerebilir. Veriler yurt dışında işlenebilir. NVIDIA tarafındaki saklama süresi uygulama tarafından belirlenmez. Bağlantı testi yalnız sabit bir test mesajı gönderir.

Sohbetin kendisi oturum belleğindedir. Kalıcı hafıza cihazda tutulur ve yedeklere girebilir. Önceki sürümlerin kaydettiği mesajlar dahil olmak üzere hafıza kayıtlarını paylaşmadan önce gözden geçirin. Cihazdaki kaydı silmek, daha önce dışa aktarılan dosyaları veya üçüncü tarafa gönderilen içeriği geri almaz. Yedek ZIP dosyalarının şifreli olduğunu varsaymayın.

Tam geri yüklemede dosya hazırlanmadan önce ve birleştirme başlangıcında hedef cihazdaki bekleyen sınav, süre ve verimlilik kayıtları denetlenir. Çakışmada oturumu uygulama üzerinden tamamlayın. Ham veriyi ve işlem kimliklerini silmeyin. Dosya biçimi değişmedi. Geri alma için uygulama verisini temizlemeden ilgili değişiklikleri Git üzerinden geri alın. Kullanıcı verilerinde uyuşmazlık varsa özgün yedek ve fotoğrafları koruyarak inceleme yapın.
