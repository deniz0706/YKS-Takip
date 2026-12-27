# AI Koç doğrulama kapsamı

## Android

Etkin akış `YksNavGraph → PremiumAiCoachScreen → AiCoachViewModel → NvidiaAiService`. Uygulama şu anda kullanıcının kendi anahtarı ile doğrudan NVIDIA’ya bağlanır. Python servisi bu bağlantının parçası değildir.

- Onay her istek için yeniden sorulur. Vazgeçmek ağ isteği başlatmaz. Çalışma özeti, hafıza ve geçmiş varsayılan olarak kapalıdır. Önceki en fazla dört tam tur ve toplam 8.000 karakter geçmişe alınır. Bu bir karakter bütçesidir. Sağlayıcıya özgü kesin token sayımı yapılmaz.
- Taslak sınırı 4.000 karakter, yanıt bütçesi 2.048 tokendır. Çalışma özeti en fazla 4.200 karakter, hafıza özeti 2.400 karakterdir. Fotoğraf yalnızca seçildiği istekte yeniden kodlanmış JPEG olarak gönderilir. Sonraki turlara görsel eklenmez.
- SSE parçaları aynı yanıt balonunu günceller. Kullanıcı iptali ve ekranın kapanması bağlantıyı keser. Eksik akış ve hata durumunda taslak geri gelir. Yeniden gönderme tekrar onay ister. HTTP 400 için aynı içerikle bir JSON denemesi yapılabilir.
- Kalıcı hafızaya yazma ayrı bir kullanıcı eylemidir. Önceki sürüm sıradan mesajları da `user_explicit` olarak işaretlemiş olabilir. Eski kayıtları otomatik silmeyin. Kullanıcı hafıza listesinden inceleyip tek tek veya topluca kaldırabilir.
- Android Keystore ile şifrelenen anahtar kullanıcı yedeğine dahil edilmez. Cihazdan kaldırma NVIDIA’daki anahtarı iptal etmez.

## Testler ve yayın sınırı

`AiMemoryBackupManagerTest` hafıza, akış, geçmiş, kimlik bilgisi kaldırma ve bozuk veriyi kapsar. `AiImageEncoderTest` geçerli ve okunamayan dosyaları kullanır. Canlı sağlayıcı, yavaş ağ, ekran değişimi, TalkBack ve fotoğraf yönü gerçek cihazda ayrıca doğrulanmalıdır.

Python servisi tek kiracılı bir geliştirme ortamı içindir. Sağlayıcı anahtarı sunucu ortamından alınır. Statik istemci anahtarını APK’ya eklemeyin. Süreç içi hız sınırı yeniden başlatma ve çoğaltma boyunca ortak kota sağlamaz. Üretim için kullanıcı kimliği, anahtar iptali, dağıtık kota, kötüye kullanım takibi ve güvenli dağıtım gerekir.

[Google Play üretken AI politikası](https://support.google.com/googleplay/android-developer/answer/13985936) geliştiriciye uygulama içinden bildirim gerektiriyor. #111 için çalışan alıcı, kimlik doğrulama, inceleme ve saklama süreci eksik. E-posta veya yalnızca yerel işaretleme yeterli kabul edilmedi. #110 için veri güvenliği beyanı ile sağlayıcının aktarım ve saklama koşulları ayrıca incelenmeli. Bu kontroller tamamlanmadan AI özelliğini yayına hazır saymayın.
