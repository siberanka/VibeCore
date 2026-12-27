# VibeCore

[English](README.md)

VibeCore; envanter menüleri, imleçle kullanılan ekranlar, HUD ve açılır bildirimler, hologramlar, rütbe rozetleri ve kaynak paketi üretimini tek proje modeli, ortak koşul/eylem/değişken motoru ve tek görsel çalışma alanıyla yöneten modüler bir Paper eklentisidir.

### Galeri

Görüntüler Paper 1.21.4 test sunucusunda, gerçek bir 1.21.4 istemcisiyle ve örnek menü, ekran, mağaza, HUD ve hologram dosyalarıyla alındı. Envanter animasyonlarındaki fare imleci, kaydedilen konumuna sonradan çizildi.

#### İmleç ekranları

Dünyada duran, nişangâhla kullanılan paneller: anahtarlar, kaydırıcılar, ilerleme çubukları, sekmeler, kaydırmalı listeler, metin girişi ve modallar.

![İmleç ekranında anahtarın açılıp kaydırıcının çevrildiği animasyon](docs/media/cursor-widgets.gif)

Anahtarlar, kaydırıcılar ve ilerleme çubukları.

| Sekmeler ve listeler | Profil sekmesi |
| :---: | :---: |
| ![Ekran sekmeleri arasında geçiş ve liste kaydırma animasyonu](docs/media/cursor-tabs.gif) | ![Takma ad alanı ve kaydırmalı liste içeren imleç ekranı](docs/media/cursor-profile.png) |
| Kaydırmalı listeli sekmeler. | Metin giriş alanı ve liste. |

| Modal | Metin girişi |
| :---: | :---: |
| ![İmleç ekranı üzerinde yardım modalı](docs/media/cursor-modal.png) | ![Ekran açıkken takma ad isteyen sohbet istemi](docs/media/text-input.png) |
| Girdiyi kendine alan modallar. | Gizli sohbet yanıtları. |

#### Yönetim paneli

Modüller, paket dağıtım ayarları, dil ve tanı bilgisi tek ekranda; İngilizce ve Türkçe. 

| Kontrol paneli | Tanı |
| :---: | :---: |
| ![Modül durumları ve paket ayarlarıyla VibeCore kontrol paneli](docs/media/admin-panel.png) | ![Sürüm, modül sayıları ve zamanlanmış görevleri gösteren tanı kutusu](docs/media/admin-diagnostics.png) |
| Modül ve paket denetimleri. | Tanı özeti. |

![Türkçe kontrol paneli](docs/media/admin-panel-tr.png)

Aynı panel Türkçe.

#### Sandık yönetim merkezi

`/vibecore admin` her modülü sandık menülerinden yönetir; eşya, mağaza ve hologramlar taslakta düzenlenir.

| Merkez | HUD öğesi |
| :---: | :---: |
| ![Her modül için kutu ve modül anahtarları olan sandık yönetim merkezi](docs/media/admin-hub.png) | ![Göster, gizle, değiştir ve animasyon düğmeli öğe sayfası](docs/media/hub-element.png) |
| Modüller ve bölümler. | Görünürlük ve animasyon denetimleri. |

| Eşya formu | Mağaza formu | Hologram formu |
| :---: | :---: | :---: |
| ![Menü eşyasının adını, açıklamasını, malzemesini ve eylemlerini düzenleyen form](docs/media/hub-item-form.png) | ![Mağaza kayıtlarını ve fiyatlarını listeleyen form](docs/media/hub-shop-form.png) | ![Hologram tuvalindeki resim, QR kodu, kafa ve yüzü düzenleyen form](docs/media/hub-hologram-form.png) |
| Menü eşyaları. | Mağaza kayıtları. | Hologram yazısı. |

#### Envanter menüleri

Üretilen kaynak paketinden koyu ve açık paneller ile özel eşyalar.

![Sunucu gezgini menüsünün koyu ve açık temada gezilme animasyonu](docs/media/menu-themes.gif)

Ayrıntı ipuçları, koyu ve açık paneller.

| Koyu | Açık |
| :---: | :---: |
| ![Özel elmas eşyalı koyu panelde sunucu gezgini menüsü](docs/media/menu-dark.png) | ![Aynı menü açık panelde](docs/media/menu-light.png) |
| Koyu panel. | Açık panel. |

#### Mağazalar ve para birimleri

Kısa mağaza dosyaları; hub, stok, limit, miktar seçici ve özel para birimli sayfalı menülere dönüşür.

| Mağaza | Miktar seçici |
| :---: | :---: |
| ![Fiyat, stok ve limit ipuçlarıyla maden mağazası animasyonu](docs/media/shop-buy.gif) | ![Satın alma miktarı seçme animasyonu](docs/media/shop-amount.gif) |
| Fiyat, stok ve limitler. | Almadan önce miktarı seçin. |

| Hub | Stok ve limit |
| :---: | :---: |
| ![Üç mağaza kategorisini listeleyen mağaza hub'ı](docs/media/shop-hub.png) | ![Alış ve satış fiyatı, stok ve günlük limit gösteren elmas ipucu](docs/media/shop-mining.png) |
| Mağaza hub'ı. | Stok ve günlük limit. |

| Özel para birimi | Tıklama eylemleri |
| :---: | :---: |
| ![Açık panelde, fiyatı mücevherle gösterilen takas mağazası](docs/media/shop-currency.png) | ![Sol, sağ ve shift tıklama eylemlerini listeleyen çiftlik mağazası ipucu](docs/media/shop-farm.png) |
| Kendi para biriminizle fiyat. | Al, sat ve hepsini sat. |

#### HUD ve popup'lar

Değişkenler ve oyuncu verisiyle çalışan yan panel, bossbar, actionbar ve başlık popup'ları; ayrıca paket karakterleriyle ekranın her yerine yerleştirilen bar, yazı ve resimler, özel nişangâh ve gizlenen vanilla parçaları.

![Köşelerde öğelerle can, zırh, açlık, hava ve deneyim barları](docs/media/hud-bars.png)

Vanilla HUD yerine barlar; kenar ve köşelere sabitlenmiş öğeler.

![Can barının azaldığı ve görev barının gizlenip gösterildiği animasyon](docs/media/hud-bars.gif)

Barlar oyuncu verisini izler; öğeler gizlenebilir, gösterilebilir ve canlandırılabilir.

| HUD | Popup |
| :---: | :---: |
| ![Bossbar, rütbe rozetli yan panel ve actionbar](docs/media/hud-sidebar.png) | ![HUD üzerinde büyük başlık popup'ı](docs/media/popup.png) |
| Yan panel, bossbar ve actionbar. | Başlık popup'ı. |

#### Hologramlar ve rütbe rozetleri

Hareketli metin, eşya ve blok satırları ve VibeCore'un çizdiği rozetler.

![Resim, logo, yüz, QR kodu, kafa ve eşyalı serbest tuval hologramı](docs/media/hologram-canvas.png)

Resim, yüz ve QR kodlu serbest tuval; satırlar süreli slaytlarla da değişir.

| Rozet önizlemesi | Simge boyayıcı |
| :---: | :---: |
| ![Yeni rütbe rozetinin renkli hücrelerle önizlemesini gösteren rozet formu](docs/media/badge-preview.png) | ![Rozet simgesini sandık ızgarasında boyama](docs/media/badge-painter.png) |
| Metin, eşya ve blok satırları. | Dünyada ve sohbette rozetler. |

#### Oyun içi sandık editörü (deneysel)

Canlı dosyaya dokunmadan menüyü taslakta yeniden düzenleyin. Ayrıntılar: [editör kılavuzu](docs/EDITOR.md).

| Düzenleme | Taslak |
| :---: | :---: |
| ![Sandık editöründe eşya taşıma, ekleme ve kopyalama animasyonu](docs/media/chest-editor.gif) | ![Menü taslağını gösteren sandık editörü](docs/media/chest-editor.png) |
| Taşıyın, ekleyin, kopyalayın. | Değişiklikler uygulanana kadar taslakta kalır. |

### Geliştirme durumu

> **VibeCore güncel sürümü 0.2.0** (2026-12-26). Aşağıda uygulandı olarak işaretlenen modüller birim testlerinden ve belirtilen yerlerde Paper 1.21.4 üzerindeki canlı denetimlerden geçer; diğerleri planlanmıştır. Yapılandırma, komutlar ve veri biçimleri 0.x sürümleri arasında değişebilir; güncellemeden önce [yükseltme notlarını](docs/UPGRADING.md) okuyun.

| Alan | Durum |
| --- | --- |
| Çekirdek: yaşam döngüsü, doğrulanan yapılandırma ve güvenli yeniden yükleme, Türkçe ve İngilizce mesajlar, modül durumları, sınırlı arka plan işçileri, tanı bilgisi | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Ortak model: kimlikler, şema geçişleri, tipli ve kapsamlı değişkenler ve değişken deposu, kalıcı glyph ve model verisi kaydı | Uygulandı, birim testleri var |
| Koşul ve eylem motoru: karşılaştırmalar, dallanma, başarısızlık kapıları, ya hep ya hiç işlenen değişken eylemleri | Uygulandı, birim testleri var |
| Envanter menüleri: durumlar, görünürlük, tıklama eylemleri ve korumalı oturumlarla YAML menüler | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Mağaza eylemleri: Vault ile para, düz eşya alma/verme, alım gücü koşulları, geri alınan işlemler | Uygulandı, birim testleri var; Vault ve bir ekonomi eklentisi, art arda tıklama, dolu envanter ve isimli eşyalarla birlikte Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Menü sayfaları ve üretilen mağazalar: sayfalı menüler, hub'lı kısa mağaza dosyaları, miktar seçici, hepsini satma, oyuncu başı limitler, yenilenen stok ve işlem kaydı | Uygulandı, birim testleri var; Vault ve bir ekonomi eklentisiyle, yeniden başlatma sonrası limitler dahil Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Yönetim paneli: modüller ve ayarlar imleç ekranından veya tıklanabilir sohbet panelinden yönetilir | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| PlaceholderAPI: VibeCore metninde `<papi:...>` ve ayrı `%vibecore_...%` genişlemesi | Uygulandı, birim testleri var; PlaceholderAPI ile Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Koşul ve önceliğe göre actionbar ve bossbar HUD'ları, elle seçim, popup'lar | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| İmleç ekranları: izleyiciye özel panel, üzerine gelme, tıklama eylemleri, anahtarlar, kaydırıcılar, ilerleme çubukları, kaydırmalı listeler, modallar, fare tekerleği; eğilme, menü, ışınlanma, ölüm, çıkış ve yeniden yüklemede güvenli kapanış | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Metin hologramları: süreli slaytlı tasarımlar, izleyiciye özel metin ve görünürlük, yerleşimler | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Hologram animasyonu (hazır ayarlar ve anahtar kareler) ve yerleştirme asası | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi; döngü hareketi gerçek istemcide örneklenerek ölçüldü; görünüşü bir insan tarafından henüz değerlendirilmedi |
| Hologram eşya ve blok satırları, imleç sekmeleri ve metin girişi, özel para birimleri (değişken destekli olan canlı denendi; eşya destekli olan birim testli) | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi; eşya ve blok satırları, sekmeler, metin girişi ve değişken destekli para birimi gerçek istemcide denendi |
| Hologram görselleri ve hareketli GIF, oyuncu kafaları, görünüm yüzleri, QR kodlar ve serbest tuval ([kılavuz](docs/HOLOGRAMS.md)); oyun içinde rozet oluşturma | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle ve gerçek istemcide denendi |
| Rütbe rozetleri: aranabilir, kopyalanabilir biçimleriyle adlandırılmış paket glyph'leri | Uygulandı, birim testleri var; sohbette çizilmiş rozet gerçek istemcide denendi |
| Rozetler için metin rasterleştirme | Planlandı |
| Java kaynak paketi: `assets/` klasöründen deterministik üretilen glyph ve item modelleri | Uygulandı, birim testleri var; glifler, eşya modelleri, arka planlar, yuva vurgusu ve birleştirilmiş paketler gerçek istemcide denendi |
| Paket dağıtımı: girişte veya komutla sunma, yanıt takibi, tut ya da at politikası | Uygulandı; paket teklifi, indirme ve uygulama gerçek istemcide denendi |
| Dahili paket barındırma: yalnız güncel paket, hash ile, hız sınırlı, varsayılan kapalı | Uygulandı, birim testleri var; HTTP davranışı Paper 1.21.4 üzerinde canlı denendi |
| Aynı kaynaklardan Bedrock paketi: font sayfaları, eşya dokuları, Geyser eşlemeleri, çeviriler | Deneysel; birim testleri var; Geyser 2.10.1 üzerinden protokol istemcisiyle indirildi ve uygulandı; Bedrock cihazında denenmedi |
| Yönetim merkezi: her modülü yöneten sandık menüleri ve değişkenler için `var` komutu | Uygulandı, birim testleri var; Paper 1.21.4 canlı sunucusunda protokol düzeyinde test istemcisiyle denendi |
| Editör: taslaklar, fark, uygulama, geri alma ve menü, mağaza, imleç ekranı, hologram ve rozetler için oyun içi editörler; varsayılan kapalı | Deneysel |
| Floodgate ile Bedrock erişimi: menüler, mağazalar, imleç ekranları ve yönetim merkezi form olarak; HUD öğeleri action bar metni olarak | Deneysel; birim testleri var; Geyser 2.10.1 üzerinden protokol istemcisiyle denendi; Bedrock cihazında denenmedi |

Planlanan bir modül `config.yml` içinde açılırsa `/vibecore status` onu `not-implemented` (henüz uygulanmadı) olarak gösterir; hiçbir özellik çalışmadan çalışıyormuş gibi sunulmaz. Ayrıntılar için [yol haritası](docs/ROADMAP.md).

### Gereksinimler ve derleme

Sunucuda Paper 1.21.4 veya daha yeni bir sürüm ve Java 21 ya da daha yenisi gerekir. Derlemek için JDK 25 ve Maven 3.9+ ile `mvn verify` çalıştırın; JAR `target/` klasörüne yazılır. PlaceholderAPI genişlemesi `extensions/placeholderapi` içinde aynı şekilde derlenir.

Derleme yeniden üretilebilir: dosya zaman damgaları `project.build.outputTimestamp` ile sabittir, bağımlılık ve eklenti sürümleri sabitlenmiştir (Paper API yalnız derlemede kullanılan bir snapshot'tır, pakete girmez) ve metin dosyaları LF satır sonuyla alınır. Aynı commit aynı JDK ile derlendiğinde JAR'lar bayt bayt aynı olur; 0.2.0 JDK 25.0.2 ile derlenmiştir. `sha256sum` ile karşılaştırabilirsiniz.

### Komutlar

`/vibecore help` herkese açıktır. `status`, `diagnostics` ve `reload` varsayılan olarak yalnız operatörlere açıktır (`vibecore.admin.*`). `/vibecore reload` bütün yapılandırmayı doğrular; tek bir hata bile varsa önceki yapılandırma etkin kalır. Menüler için `/vibecore menu open <menü> [oyuncu]`, `close [oyuncu]` ve `list` kullanılır; başka oyuncu adına işlem `.others` yetkisi ister ve menünün kendi yetkisi her zaman görüntüleyen oyuncuya göre denetlenir.

### Yönetim merkezi

`/vibecore admin` (operatörler, `vibecore.admin.panel`), bütün modülleri dosya düzenlemeden yöneten bir sandık menüsü açar. Her düğme sizin adınıza sıradan bir VibeCore komutu çalıştırır; yalnız o komutun izniyle çalışır ve kullanamayacağınız düğmeler gösterilmez. Menüden eşya alınamaz, menüye eşya konamaz.

VibeCore kaynak paketini yükleyen oyuncular menüyü giydirilmiş görür: kendi koyu arka planı, tek bir simge ailesi, altında durum camıyla gruplanmış modüller ve üstte sürüm bilgisi. `pack.yml` içindeki `hub-theme: light` açık arka plana geçer, `hub-theme: none` vanilla sandığı korur. Paket yoksa, henüz yüklenmemişse, reddedilmişse ve Bedrock oyuncularında menü aynı adlar, açıklamalar ve tıklamalarla sade vanilla eşyaları kullanır.

| Sayfa | Yapılabilenler |
| --- | --- |
| Ana sayfa | Modülleri açıp kapatma (editör modülü ayrıca `vibecore.editor.admin` ister), yeniden yükleme, tanı, modül durumu |
| Ayarlar | Varsayılan dil; girişte paketi önerme, paketi zorunlu tutma, dahili paket sunucusu |
| Menüler, Mağazalar, İmleç ekranları | Kendinize veya seçtiğiniz oyuncuya açma; mağazayı dışa aktarma; mağaza merkezi ve işlem günlüğü; ekran kapatma |
| HUD ve popup'lar | HUD gösterme, gizleme, sıfırlama; bir oyuncuya veya herkese popup gönderme |
| Hologramlar | Tasarım yerleştirme, yerleşimleri listeleme, oraya gitme, taşıma, kaldırma, asa, geri alma |
| Rozetler | Önizleme ve kopyalama |
| Kaynak paketi | Durum, derleme, gönderme, tasarım geçmişi, geri alma ve yineleme |
| Değişkenler | Tanımlı değişkenleri okuma, ayarlama, sıfırlama |
| Editör | Fark, doğrulama, uygulama ve geri alma ile taslaklar; menü yerleşimi ve eşya özellikleri; mağaza ürünleri ve fiyatları; hologram yazıları; imleç ekranı oluşturucu; hologram slaytları, süreleri ve hazır animasyon |

Editör sayfaları editör modülü çalışırken kullanılır ([kılavuz](docs/EDITOR.md)). `config.yml` içindeki diğer anahtarlar (komut izin listesi ve `editor.allow-command-effects` gibi) yalnız dosyadan değişir.

`/vibecore var list|get|set|add|toggle|reset` (`vibecore.variables`, operatörler) tanımlı değişkenleri okur ve değiştirir; böylece başka eklentiler menü ve HUD'ları yönlendirebilir: `/vibecore var set <değişken> <oyuncu|-> <değer>` ve `/vibecore var add <değişken> <oyuncu|-> <sayı>`. Oturum değişkenlerine ve mağaza sayaçlarına erişilemez.

### Yönetim paneli

`/vibecore panel` (kısaca `/vc panel`), imleç modülü çalışıyorsa eklentinin veri klasöründeki düzenlenebilir `screens/admin.yml` ekranını açar. Ekran açılamazsa tıklanabilir sohbet paneli görüntülenir. `/vibecore panel chat` doğrudan sohbet panelini açar. Konsol ve RCON durumu listeler ve aynı işlemleri çalıştırabilir. Her panel komutu ve yönetim efekti varsayılan olarak operatörlere verilen `vibecore.admin.panel` iznini gerektirir.

| Komut | Ek izin |
| --- | --- |
| `/vibecore panel`, `/vibecore panel chat` | ? |
| `/vibecore panel module <id> on\|off\|toggle` | `vibecore.admin.modules` |
| `/vibecore panel setting <key> on\|off\|toggle` | `vibecore.admin.settings` |
| `/vibecore panel locale <en\|tr>` | `vibecore.admin.settings` |
| `/vibecore panel reload` | `vibecore.admin.reload` |
| `/vibecore panel pack-build` | `vibecore.pack.build` |
| `/vibecore panel pack-send-all` | `vibecore.pack.send`, `vibecore.pack.send.all` |
| `/vibecore panel diagnostics` | `vibecore.admin.diagnostics` |

Yönetilebilir modüller `menu`, `cursor`, `hud`, `hologram`, `badge` ve `pack` modülleridir. Ayarlar `pack.send-on-join`, `pack.required` ve `pack.host.enabled` ile sınırlıdır. Değişiklikler `config.yml` dosyasındaki tek bir yalın değeri değiştirir, girintiyi, yorumları ve satır sonlarını korur. Dahili paket sunucusunu açmak için geçerli bir `pack.host.public-url` gerekir. Dil komutu panel dilini ve sunucunun varsayılan mesaj dilini ayarlar.

Menüler ve imleç ekranları `emit: {type: admin, action: module-toggle, module: cursor}` gibi yönetim efektlerini kullanabilir. Oyuncunun izinleri işlem sırasında yeniden denetlenir. Metinde `<module:menu>` ve `<setting:pack.required>`, koşullarda `{module: menu}` ve `{setting: pack.required}` kullanılabilir.

### Menüler

`config.yml` içinde `modules.menu: true` ile açılır. Menüler `plugins/VibeCore/menus/` altındaki YAML dosyalarıdır; `menus/shop/main.yml` dosyası `shop/main` menüsü olur. Değişkenler `variables.yml` içinde tanımlanır, kalıcı değerler `data/variables.txt` dosyasına yazılır. Örnek için `/vibecore menu open example`.

- Açık menüdeki her etkileşim iptal edilir: iki envanterdeki tıklamalar, shift ve sayı tuşu taşımaları, çift tıklama, sürükleme, bırakma ve ikinci ele alma. Yalnız görünür bir öğeye yapılan sol, sağ, shift-sol, shift-sağ ve orta tıklama o öğenin eylemlerini çalıştırır.
- Menü yetkisi her tıklamada yeniden denetlenir; her eylem zinciri kendi koşullarını yeniden kontrol eder ve değişken değişikliklerini ya hep ya hiç kaydeder.
- Tıklamalar oturum başına sınırlanır; önceki tıklama sürerken yenisi yok sayılır. Kapanış eylemleri tam bir kez çalışır ve menüyü yeniden açamaz.
- Öğeler `model: namespace:anahtar` (item_model bileşeni), `custom-model-data: sayı` ve `player_head` için `head: viewer`, oyuncu UUID'si ya da textures.minecraft.net adresine işaret eden bir skin texture değeri alır.
- `emit: {type: connect, server: lobby}` oyuncuyu BungeeCord veya Velocity proxy'sinin başka bir sunucusuna gönderir (proxy yoksa bir şey olmaz). `emit: {type: link, url: "https://magaza.example.com", text: "<green>Mağazayı aç"}` sohbete tıklanabilir bağlantı yazar; yalnız sabit `https://` adresleri kabul edilir, ödeme tamamen mağazada kalır. VibeCore'da ödeme, webhook veya teslimat işleme yoktur.
- `emit: {type: input, var: nickname, prompt: "...", timeout: 30}` menüyü kapatıp tek bir sohbet mesajı bekler. Mesaj herkese yayınlanmaz; `iptal` veya `cancel` vazgeçer, değer değişkene göre doğrulanır (yalnız online-player veya persistent-player) ve menü yeniden açılır. Cevaptan sonraki 1,5 saniye içinde (`config.yml` içinde `chat-input.grace-millis`, 0 ile 10000) oyuncunun yazdıkları da yayınlanmaz ve cevabın zaten alındığı kendisine bildirilir.
- Metinler yerleşik oyuncu verisi için `<data:ad>`, kuruluysa PlaceholderAPI için `<papi:tanım>` kabul eder; koşullar `{data: ad}` karşılaştırabilir. Yerleşik veriler: name, uuid, world, biome, gamemode, health, max-health, food, saturation, armor, air, level, exp, x, y, z, ping, online, time, flying, sneaking, balance, group, prefix ve suffix.
- `balance` sunucu ekonomisidir (Vault). `group`, `prefix` ve `suffix`, Vault'a kayıtlı izin veya sohbet eklentisinden gelir ve yoksa boştur; `<prefix>` ve `<suffix>` renkleriyle, `<data:prefix>` renksiz gösterir. VibeCore bunları yalnız okur, hiçbir yetki vermez. Örnek: `visible: {compare: {left: {data: group}, op: "==", right: vip}}`.
- Diğer eklentiler (skor tablosu, tab listesi, sohbet) VibeCore değerlerini [extensions/placeholderapi](extensions/placeholderapi/README.md) içindeki ayrı PlaceholderAPI genişlemesiyle gösterebilir (PlaceholderAPI'yi genişlettiği için GPL-3.0-or-later; JAR'ı `plugins/PlaceholderAPI/expansions/` içine koyup `/papi reload` çalıştırın): `%vibecore_var_<değişken>%` (oyuncunun değeri ya da persistent-global değişkenin sunucu değeri; oturum değişkenleri asla açılmaz), `%vibecore_glyph_<glyph>%`, `%vibecore_badge_<rozet>%` (rozetin glyph'i) ve `%vibecore_badgename_<rozet>%`. Örnek: `%vibecore_var_example/clicks%`. Bilinmeyen yer tutucular değiştirilmeden kalır. Genişleme yalnız okur. VibeCore metnindeki `<papi:...>` artık `/` içeren tanımları da kabul eder, örneğin `<papi:vibecore_var_example/clicks>`.
- `emit: {type: command, as: console, run: "give <player> diamond 1"}` zincir kaydedildikten sonra komut çalıştırır. Komut adı `config.yml` içindeki `actions.allowed-commands` listesinde olmalıdır; operatör, durdurma ve yeniden yükleme komutları her zaman reddedilir. Yalnız `<player>`, `<uuid>` ve sayı ya da doğru/yanlış `<var:key>` değerleri eklenebilir, böylece oyuncunun yazdığı metin komut sözdizimine dönüşemez. Konsol komutları menü ve oyuncu adıyla günlüğe yazılır; `as: player` oyuncunun kendi yetkileriyle çalışır.
- `cooldown: {var: daily, seconds: 86400, fail: "<red>Bekle: <remaining>"}` sayı değişkeninde tutulan zamandan bu yana süre dolana kadar zinciri durdurur; değişkenin kapsamı bekleme süresini oturum, oyuncu veya sunucu geneli yapar.
- Mağaza efektleri `money-take`, `money-give`, `item-take`, `item-give` ve koşullar `has-money`, `has-item`, `has-permission` her zincirde kullanılabilir. Para için Vault ve bir ekonomi eklentisi gerekir. Yalnız düz eşyalar sayılır ve alınır; isimli veya büyülü bir eşya asla tüketilmez. Alımlar verilmeden önce aynı anlık görüntüde yapılır; bir adım veya değişken değişiklikleri başarısız olursa önceki adımlar geri alınır, geri alınamayan işlem `data/transactions.log` dosyasına yazılır.
- `open-command: [shop, market]` (ad veya liste; küçük harf `a-z0-9_-`, en çok 32 karakter) `/shop` ve `/market` komutlarını `/vibecore menu open` ile aynı yetki denetimleriyle menüyü açan kısa komutlar olarak kaydeder. Yeniden yükleme ve durdurmada eklenir/kaldırılır, tamamlama yenilenir. Başka bir menünün, VibeCore'un (`vibecore`, `vc`) veya mevcut bir sunucu komutunun adı sorun olarak bildirilir, menüler eskisi gibi kalır; hiçbir şey ezilmez.
- Menü komutundan sonra yazılan kelimeler başlık, ad, lore ve mesajlarda `{arg1}`–`{arg9}` ve `{args}` (hepsi) olarak kullanılır; en çok 9 kelime, her biri 64 karakter, kontrol, biçim ve `§` karakteri olmadan; düz metin olarak eklenir, yani MiniMessage etiketleri uygulanmaz, gösterilir. `/vibecore menu open <menü> <oyuncu> kelimeler...` içinde üçüncü kelime oyuncudur; kendin için `-` yaz. Argümanlar asla komutlara eklenmez: `{arg` içeren `emit: command` şablonları reddedilir, çünkü serbest metnin orada güvenli türlü bir biçimi yoktur.
- `/vibecore reload` bütün menü ve değişken dosyalarını birlikte doğrular; hatalı dosya önceki menüleri etkin bırakır.

### Sayfalar

Bir menü sığandan fazla öğe gösterebilir. Bir slot bölgesi tanımla ve girdileri (slotsuz normal öğe tanımları; `material`, `name`, `lore`, `states`, `visible`, `actions` anahtarları aynıdır) altına yaz:

```yaml
rows: 4
title: "<dark_gray>Bloklar <gray>({page}/{pages})"
pages:
  slots: "10-16,19-25"      # aralıklar ve sayılar; girdiler bu sırayla dolar
  entries:
    stone: {material: stone, name: "<white>Taş"}
    dirt:  {material: dirt,  name: "<white>Toprak"}
items:                      # sabit öğeler her sayfada görünür, bölge slotlarını kullanamaz
  next:
    slot: 35
    material: arrow
    states:
      - when: {not: {page: has-next}}   # son sayfada grileşir
        material: gray_dye
    actions:
      left: [{emit: {type: page, to: next}}]    # next, previous, first veya last
```

- `k` bölge slotu için `n`. sayfa `[n*k, (n+1)*k)` girdilerini gösterir; boş bölge tek sayfadır; menü başına en çok 1080 girdi. `{page}` ve `{pages}` (1'den başlar) başlık, ad, lore ve mesajlarda çalışır; sayfa değişince başlık yenilenir.
- Sayfa sunucuda oyuncunun oturumunda tutulur. Tıklama, o slotta o sayfada gösterilen girdiyle eşleştirilir ve tıklama anında yeniden doğrulanır; sayfa değişimi aynı envanteri yerinde çizer. Son sayfada `next` (veya ilk sayfada `previous`) hiçbir şey yapmaz, hata göstermez.
- `{page: has-next}` ve `{page: has-previous}` koşulları `states`, `visible` ve `if` içinde çalışır. Tam örnek: `menus/paged.yml`.
- Miktar seçici için `emit: {type: quantity, add: 16}` (veya `set: 1`; menünün `max-quantity` değeriyle sınırlı, 1–64), `money-*` ve `item-*` etkilerinde miktarı oyuncunun miktarıyla çarpan `times: quantity` ve `{qty}`, `{price:N}`, `{cost:N}` (N × miktar), `{items:N}`, `{item:material}` yer tutucuları vardır. `{lang:shop.key|a|b}` hazır veya değiştirilmiş bir mesajı ekler (`{0}`–`{3}` yerine konur). Fiyatlar dile göre biçimlenir: İngilizce `1,234.50`, Türkçe `1.234,50`.
- `emit: {type: sell-all, material: wheat, amount: 16, price: 8, max: 2304}` oyuncudaki o malzemenin bütün düz eşyalarını (en çok `max`, asla 2304'ten fazla değil) alır ve her `amount` eşya için `price` öder; ödeme iki ondalığa aşağı yuvarlanır, hepsi tek bir ya-hep-ya-hiç işlemdir. Satacak şey yoksa veya ödeme sıfıra yuvarlanıyorsa reddedilir.

### Mağazalar

Alış ve satış eylemlerini elle yazmak yerine `plugins/VibeCore/shops/` içine kısa bir dosya yaz (`modules.menu: true` gerekir; `shops/example.yml` iki sayfalı eksiksiz bir mağazadır):

```yaml
schema-version: 1
title: "<dark_green>Çiftlik mağazası <gray>({page}/{pages})"
rows: 6                          # 3–6, varsayılan 6
open-command: [farmshop]         # menülerle aynı kurallar
permission: vibecore.shop.farm   # isteğe bağlı
category: {name: "<green>Çiftlik", icon: wheat, slot: 1}   # isteğe bağlı: mağazayı merkezde listeler
confirm: false                   # true: tıklama miktar seçiciyi açar (girdi bazında da olur)
shift-multiplier: 4              # shift + sol tıkla alınan paket sayısı
sell-all-max: 2304               # shift + sağ tıkla satılan en çok eşya
filler: gray_stained_glass_pane  # kenar öğesi veya none
feedback:                        # isteğe bağlı; {amount}, {price}, {item} doldurulur
  buy-message: "<green>Teşekkürler! {amount}x {item}, {price}."
  buy-sound: entity.player.levelup   # veya none
entries:                         # dosya sırası görüntü sırasıdır
  wheat:   {material: wheat,   amount: 16, buy: 24.0, sell: 8.0}
  carrot:  {material: carrot,  amount: 16, buy: 30,   sell: 10}
  diamond: {material: diamond, amount: 1,  buy: 500}      # satış fiyatı yok: satılamaz
```

- Fiyatlar `amount` eşya içindir. Fiyat pozitif, sonlu, en çok iki ondalıklı ve en fazla 100.000.000 olmalıdır; `amount` 1–64 ve eşyanın yığın boyutunu aşmaz. Girdi anahtarları: `material` (zorunlu), `amount`, `buy`, `sell` (en az biri), `name`, `lore` (ek satırlar, en çok 8), `permission` (girdiyi gizler, tıklamayı reddeder) ve `confirm`. Her sorun dosya ve yolla bildirilir; geçersiz mağaza önceki menüleri etkin bırakır.
- Her mağaza sıradan sayfalı bir menüye derlenir: `vibecore:shops/<dosya adı>` (`shops/farm.yml` dosyası `vibecore:shops/farm` olur; `wheat` girdisinin miktar seçicisi `vibecore:shops/farm/wheat`). Kenar, uçlarda grileşen önceki/sonraki düğmeleri, sayfa sayacı, kapat düğmesi, fiyat ve tıklama lore'u, karşılanabilir / "elinde yok" durumu ve kategori varsa merkeze dönüş düğmesi içerir.
- Tıklamalar: sol bir paket alır, sağ bir paket satar, shift + sol `shift-multiplier` paket alır, shift + sağ `sell-all-max`'a kadar bütün düz eşleşen eşyaları satar. Alışta önce para alınır sonra eşya verilir (envanter doluysa geri alınır); satışta önce tam düz eşyalar alınır sonra ödeme yapılır. İsimli, büyülü veya özelleştirilmiş eşyalar asla alınmaz. Varsayılan para birimindeki işlemler Vault ve bir ekonomi eklentisi gerektirir; yoksa mağaza yine açılır, bu işlemler açık bir mesajla reddedilir. Tıklama özeti ve mesajlar yerelleştirilmiştir (`lang/` içinde `shop.*` anahtarları); `feedback` mesajı ve sesi mağaza bazında değiştirir.
- `confirm: true` (mağaza veya girdi) ile tıklama o girdi için dört satırlık bir miktar seçici açar: `-64`, `-16`, `-1`, `+1`, `+16`, `+64` miktarı (paket olarak) değiştirir, alış ve satış düğmeleri anlık toplamı gösterir ve işlemi çalıştırır. Miktar seçici alım gücünü bütün miktar için denetler: toplam fiyat oyuncudaki paradan fazlaysa satın alma düğmesi grileşir, oyuncuda miktarın gerektirdiğinden az eşya varsa satış düğmesi grileşir. Geri düğmesi mağazayı oyuncunun geldiği sayfada yeniden açar.
- **Merkez:** `category` (`name`, `icon`, sıralama için `slot`, `lore`) taşıyan mağazalar `/vibecore shop` ile açılan sayfalı bir menüde listelenir; görüntüleyenin açamayacağı mağazalar gizlenir. Ayrılmış `shops/hub.yml` dosyası merkezin `title`, `permission` ve `open-command` (ör. `/shops`) değerlerini belirler. Merkez `vibecore:shops/hub` menüsüdür.
- `/vibecore shop export <mağaza>` üretilen menüleri normal YAML olarak `menus/shop-<mağaza>.yml` (menü `vibecore:shop-<mağaza>`; miktar seçiciler için `menus/shop-<mağaza>/<girdi>.yml`) dosyalarına yazar; sihirbazın ötesinde düzenleyebilirsin. Var olan dosyalar asla ezilmez, dosyalar atomik yazılır ve kopya mağazayla çakışmasın diye `open-command` dışarıda bırakılır; kopyayı kullanmak için mağaza dosyasını kaldır veya yeniden adlandır ve `/vibecore reload` çalıştır.
- **Gizli girdiler boşluk bırakmaz.** `permission` veya `visible` koşuluyla gizlenen girdi o oyuncu için listeden çıkar ve sonrakiler yukarı kayar; sayfalar hep dolu olur, sayfa sayısı oyuncunun gördüklerine göre değişir. Tıklama ekrandakini kullanır ama tıklama anında yeniden denetlenir; ekran çizildikten sonra yetkisi giden oyuncunun tıklaması reddedilir.
- **Belirli sayfada açma:** `/vibecore menu open <menü> [oyuncu] [page:N]` ve `/vibecore shop open <mağaza> [oyuncu] [page:N]` N. sayfada açar (1'den başlar; sondan büyük sayfa son sayfayı açar). `page:N` menü adından sonra herhangi bir yerde olabilir; ilki sayfa olarak alınır ve menü argümanı olarak iletilmez. Menülerde `emit: {type: open, menu: ..., page: 3}` sayfa açar, `page: return` menüyü, bu menünün açıldığı sayfada yeniden açar; seçicinin geri düğmesi ve mağazanın merkez düğmesi bunu kullanır.

#### Para birimleri

Mağazada `currency: tokens` kullanın. Her ürün kendi para birimini seçebilir. Kalıcı oyuncu değişkeni, eşya veya sunucu ekonomisi ile ödeme yapılabilir. Jeton mağazasının kurulum örneği ve fiyat yer tutucuları [mağaza kılavuzunda](docs/SHOPS.md).

#### Limit ve stok

```yaml
entries:
  golden_carrot:
    material: golden_carrot
    amount: 8
    buy: 96
    limit: {amount: 5, per: day, scope: player, sells: false}   # per: day | week | forever; scope: player | server
    stock: {amount: 100, restock: 6h}                         # tüm oyuncular için ortak; restock isteğe bağlı
```

- İkisi de **paket** sayar (bir alış tıklaması bir pakettir; shift ile `shift-multiplier` paket, seçici miktarı kadar paket alınır). `limit.amount` bir oyuncunun (`scope: server` ile bütün oyuncuların toplamda) dönem başına alabileceği en çok pakettir. `sells: true` ile aynı miktar satışı da sınırlar ve ayrı sayılır; bu durumda o girdi için "hepsini sat" (shift + sağ) sunulmaz, çünkü kaç paket satacağı önceden bilinmez. `stock.amount` mağazanın herkes için tuttuğu miktardır; mağazaya satış stoku artırmaz. `restock` (`30m`, `6h`, `1d12h`, `1w`; 1 dakika–366 gün) stoku o uzunluktaki her sınırda tam doluya getirir; verilmezse stok hiç dolmaz.
- Dönemler `config.yml` içindeki **saat dilimine** göre işler: `shop.timezone: system` (varsayılan, sunucunun işletim sistemi dilimi), `Europe/Istanbul` gibi bir ad veya `UTC+03:00` gibi bir sapma. Gün gece yarısından gece yarısına, hafta Pazartesi 00:00'dan Pazartesi 00:00'a sürer; yeniden stok aralığı o dilimde 1970-01-01 gece yarısından sayılır (`6h` 00:00, 06:00, 12:00 ve 18:00'de sıfırlanır). Yaz saati değişimi en çok bir pencereyi kısaltır veya uzatır. Dilim değişikliği yeniden yüklemede uygulanır; sayaçlar saklı pencerelerini korur, bu yüzden değişiklik bir kez sıfırlamayı birkaç saat kaydırabilir.
- Lore "Sınır: x/N kaldı" veya "Stokta: x/N" gösterir; bir şey kullanıldıysa sıfırlanmaya kalan süreyi de ekler. Stok bittiğinde veya sınıra ulaşıldığında girdi "şu an alınamaz" gösterir ve tıklama, ne kadar kaldığını söyleyen bir mesajla reddedilir. Sınırı veya stoku aşacak bir alış bütünüyle reddedilir, asla kısmen verilmez; sayaçlar para ve eşyalarla aynı adımda yazılır, sayaç kaydedilemezse işlem geri alınır.
- **Sayaçlar nerede:** her limit ve stok, `window:used` tutan gizli kalıcı bir metin değişkenidir: `vibecore-generated:shop/<mağaza>/<girdi>/<buy|sell|stock>`. `vibecore-generated` ad alanı ayrılmıştır: `variables.yml` kullanamaz, değişkenler `variables.yml` içinde veya menülerde görünmez ve oyuncu başına değer sınırına sayılmaz. Her yeniden yüklemeden sonra yeniden tanımlanırlar; değerler diğer kalıcı değerlerle birlikte (`data/variables.txt`) alıştan yaklaşık bir saniye sonra ve kapanışta kaydedilir. Mağaza dosyasından kaldırılan limit veya stokun değeri yetim değer olarak saklanır, geri eklenirse yeniden alınır. Oyuncu başına sayaçlar pencere geçse de dosyada kalır; sonraki alışta üzerine yazılır.
- `/vibecore shop export` limit ve stoku dışarıda bırakır, çünkü bunlar mağaza dosyasına aittir.
- `has-money` ve `has-item` `times: quantity` kabul eder (`has-money: {amount: 24, times: quantity}`); `has-quota: {key: ..., amount: 1, times: quantity}` bir limit veya stokta yer olup olmadığını sorar. Mağaza derleyicisi bunları seçicinin düğmeleri için kullanır; `times: quantity` yalnız miktar seçici menülerinde çalışır.

#### Mağaza günlüğü

Tamamlanan her mağaza işlemi `data/transactions.log` dosyasına eklenir (geri alınamayan işlemlerin kaydedildiği aynı dosya): `2026-12-05T10:15:30Z shop-trade player=<uuid> name=Steve shop=farm entry=wheat kind=buy material=wheat amount=16 price=24`. `/vibecore shop log [oyuncu] [sınır]` (`vibecore.shop.log`) en yeniden başlayarak zaman (mağaza saat diliminde), oyuncu, eşya, miktar ve fiyatı gösterir; `sınır` 1–50'dir (varsayılan 10). Dosyanın yalnız son 512 KiB'ı okunur ve 8 MiB'ı aşınca dosya `transactions.log.1` olarak kenara alınır.

Komutlar: `/vibecore shop` (merkez), `/vibecore shop open <mağaza> [oyuncu] [page:N]` (`vibecore.shop.open`, başka oyuncu için `vibecore.shop.open.others`), `/vibecore shop list` (`vibecore.shop.list`), `/vibecore shop export <mağaza>` (`vibecore.shop.export`), `/vibecore shop log [oyuncu] [sınır]` (`vibecore.shop.log`); mağazanın kendi yetkisi her zaman görüntüleyen oyuncuya göre denetlenir.

### İmleç ekranları

`modules.cursor: true` ile açılır; yeniden yükleyip `/vibecore screen open example` çalıştırın. Nişangâhla hedefleyin, iki fare tuşundan biriyle tıklayın, kapatmak için eğilin. Panel açıldığı yerde kalır; açılış noktasından üç bloktan fazla uzaklaşınca, menü açılınca, ışınlanma, dünya değişimi, ölüm, çıkış veya yeniden yüklemede kapanır. Ekran açıkken blok kırma, koyma ve saldırı engellenir. Panel yalnız açan oyuncuya gösterilir ve dünyaya kaydedilmez.

Ekranlar dosya düzenlemeden oyun içinde de kurulabilir: şablonlar, temalar, nişangâh ve tekerlekle öğe yerleştirme ve deneme görünümü ([editör kılavuzu](docs/EDITOR.md#building-cursor-screens-in-game), İngilizce).

Ekran dosyaları `screens/` altındadır; `screens/shop/main.yml` dosyası `vibecore:shop/main` olur. `schema-version: 1`, 0,5–6 blok genişlik/yükseklik ve 1–5 blok `distance` gerekir; isteğe bağlı `permission`, sekiz haneli ARGB `background` ve MiniMessage `sneak-hint` verilebilir.

Her öğe benzersiz bir `key` ve üst kapsayıcının sol üst köşesinden normalleştirilmiş `x`, `y`, `width`, `height` alır. İmlecin altındaki son görünür ve etkin etkileşimli öğe girdiyi alır. Modal kapsayıcısı dışındaki öğeler isteğe bağlı `visible` koşulu kabul eder. Düğme, anahtar, kaydırıcı ve listelerde `enabled` da kullanılabilir. Koşullar girdi anında yeniden denetlenir. Eylemler menü sözdizimini ve komut izin listesini kullanır. Doğrulama başarısız olursa yeniden yükleme önceki kataloğu korur.

| `type` | Öğe anahtarları |
| --- | --- |
| `button` (varsayılan) | `text`, isteğe bağlı `hover-text`, `click` |
| `label` | `text`; `<glyph:id>` resmi olabilir. Tıklanamaz. |
| `toggle` | Mantıksal `var`, `text-on`, `text-off`, isteğe bağlı `hover-text-on`, `hover-text-off`, `on-change` |
| `slider` | Sayısal `var`, `min`, `max`, `step`, isteğe bağlı `text`, `hover-text`, `on-change`. Çubuğa tıklayın (ilk ve son hücrenin tamamı `min` ve `max` değerini seçer) veya üzerindeyken tekerleği çevirin. |
| `progress` | Sayısal `value` (sabit değer, `{var: key}` veya `{data: name}`), `min`, `max`, isteğe bağlı `{percent}` içeren `text`. Yalnızca gösterim içindir. |
| `list` | `rows-visible` (1–10), normalleştirilmiş `row-height`, en çok 200 `entries` kaydı. Her kayıt `key`, `text` ve isteğe bağlı `hover-text`, `visible`, `enabled`, `click` alır. Gösterge ilk görünür satırı ve görünür kayıtların toplamını gösterir. Satır metni satıra sığdırılır; aşağıdaki alt sınıra sığmayan metin, satır yeterince yüksekse ikinci satıra kayar. Görünen tüm satırlar aynı yazı boyutunu kullanır. Satırlar `min-scale` değerinin (0.4–1, varsayılan 0.5) altına küçülmez; daha uzun olanlar üç noktayla kısaltılır (kimlik ve yollar son bölümü korunarak ortadan) ve üzerine gelindiğinde tam metin bir ipucu kutusunda gösterilir. Her bileşen `min-scale` alabilir (varsayılan 0.4). Bir ızgaradaki düğme veya anahtarların da aynı boyutu kullanması için hepsine aynı `fit-group: ad` değerini verin (sekme çubuğu bunu kendiliğinden yapar). |
| `modal` | Koordinatları modala göre belirlenen `elements` ve isteğe bağlı `dismiss-outside` (varsayılan false). Açılana kadar gizlidir. Oturumda bir modal etkin olabilir ve imleç girdisi modalın sınırları içinde değerlendirilir. |

`emit: {type: modal, open: controls}` modalı açar veya etkin modalın yerine geçirir. `emit: {type: modal, close: controls}` veya `close: true` ile kapatılır. `emit: {type: scroll, list: shortcuts, by: -1}` veya `by: 1` ile bir düğme etkin listeyi kaydırabilir. Kaydırma konumu oturuma özeldir. Hızlı erişim çubuğu değişikliği, imleç uygun bir kaydırıcının veya listenin üzerindeyken engellenir. Aşağı kaydırma listeyi aşağı götürür; yukarı kaydırma kaydırıcının değerini artırır. Dokuz yuvalı çubuktaki en kısa geçiş yönü belirler (8→0 aşağı, 0→8 yukarı sayılır). Sayı tuşları tekerlekle aynı olayı üretir. Tıklamalar 150 ms, tekerlek adımları ayrıca 40 ms aralıkla işlenir.

Kaydırıcı aralığı sonludur ve en çok 1.000 adım içerir. Son aralık `step` değerinden kısa olsa bile uç değerler seçilebilir. `on-change`, aynı eylem zincirinde hazırlanmış yeni değeri görür. Efektler değişiklik kaydedildikten sonra uygulanır. Ekran başına modal içeriği dahil 64 öğe ve arka plan ile imleç dahil oturum başına 128 TextDisplay sınırı vardır. Listeler görünümdeki her satır ve gösterge için bir görüntü kullanır. Çubuklar için bir görüntü ve isteğe bağlı açıklama için bir görüntü ayrılır. Her modal bir arka plan görüntüsü kullanır.

`/vibecore screen open <ekran> [oyuncu]`, `close [oyuncu]` ve `list` komutları ayrı yetkilerle çalışır.

#### Sekmeler ve metin girişi

`tabs` içinde `id`, `label` ve isteğe bağlı `icon` ile `permission` alanlarını tanımlayın. Bileşenleri `tab: profil` ile sekmeye bağlayın. Çubuk panelin üst 0.15'lik bölümünü kaplar; modal dışındaki bileşenler bunun altında başlamalıdır. Sekme çubuğunda imleçle, tıklayarak veya tekerlekle geçiş yapılabilir. Eylemler `tab:profil`, `next-tab` ve `previous-tab`.

`text-input` bileşeni bir oyuncu veya oturum metin değişkenine `var` ile bağlanır. `prompt` sohbet istemini, `text` ise `{value}` değerinin gösterileceği metni belirler. `timeout`, `max-length` ve `pattern` isteğe bağlıdır. Yanıt genel sohbete gitmez. İptal etmek için `iptal` veya `cancel` yazın. Cevaptan sonra `chat-input.grace-millis` (varsayılan 1500) süresi içinde yazılanlar da genel sohbete gitmez.

### HUD ve popup'lar

`modules.hud: true` ile açılır. HUD'lar `huds/`, popup'lar `popups/` klasöründeki YAML dosyalarıdır. Her oyuncu, en yüksek `priority` ve sonra ada göre `when` koşulu tutan ilk HUD'u görür; HUD actionbar metni, bossbar (metin, renk, görünüm ve `value`/`max` ilerlemesi), sidebar (sağdaki liste) veya bunların herhangi bir karışımını içerir ve `refresh-ticks` aralığıyla yenilenir. `sidebar` bir `title` ve 1-15 `lines` alır; satır metin veya `{text, when}` olabilir (koşul tutmazken gizlenir), `""` boş satırdır ve skor sayıları gizlidir. Her oyuncu için ayrı bir scoreboard kullanılır; HUD gizlenince, değişince veya modül durunca önceki geri verilir, başka bir eklenti oyuncuya farklı bir scoreboard verirse ona dokunulmaz. Önceki scoreboard çıkışta, reload'da ve eklenti kapanırken de geri verilir. Can, açlık, zırh, deneyim ve hotbar sunucudan oyuncu bazında gizlenemez.

> **İsim etiketi takımları:** sidebar oyuncuya kendi scoreboard'unu verir. Gösterildiği sürece sunucunun ana scoreboard'undaki takımlar (isim etiketi ön ekleri, renkler, görünürlük ve çarpışma kuralları) o oyuncunun gördüklerine uygulanmaz. Bu takımlara dayanan bir eklentiyle birlikte `sidebar` kullanmayın. `/vibecore hud show|hide|reset|who` oyuncu çıkana kadar seçimi değiştirir veya açıklar; `when` koşulu olan bir HUD'u oyuncu kendisi için yalnızca koşul tutarken seçebilir (yetki, grup veya başka veri). `/vibecore popup <popup> <oyuncu|*>` 0,5–600 saniyelik başlık veya actionbar popup'ını oyuncu başına 8'lik sıraya ekler.

### Öğeler: ekranın her yerine bar, yazı ve resim

Bir HUD ayrıca `elements` taşıyabilir: kaynak paketi karakterleriyle çizilir ve ekranın dokuz noktasından birine (`top-left`, `top`, `top-right`, `left`, `center`, `right`, `bottom-left`, `bottom`, `bottom-right`) GUI pikseli cinsinden `x`/`y` kaymasıyla sabitlenir (artı değer sağa ve aşağı, -400 ile 400 arası). `hud` ve `pack` modülleri gerekir; değiştirdikten sonra `/vibecore pack build` (veya reload) çalıştırın.

```yaml
# huds/survival.yml
schema-version: 1
priority: 10
refresh-ticks: 5
elements:
  health: {type: bar, source: health, anchor: bottom, x: -50, y: -30}
  food:   {type: bar, source: food, anchor: bottom, x: 50, y: -30, reverse: true}
  armor:  {type: bar, source: armor, anchor: bottom, x: -50, y: -41, fill: "#c9d1d9"}
  air:    {type: bar, source: air, anchor: bottom, x: 50, y: -41, reverse: true}
  xp:     {type: bar, source: xp, style: smooth, segments: 90, anchor: bottom, y: -24}
  level:  {type: text, anchor: bottom, y: -38, text: "<green><data:level>"}
  logo:   {type: image, image: logo.png, anchor: top-right, x: -6, y: 6, animation: {type: sway, period: 40, distance: 3}}
```

- `bar`: `source` `health`, `food`, `armor`, `air`, `xp` veya `custom` olabilir (`value` ve `max`: sayı, `{var: ...}` veya `{data: ...}`). `style` `icons`, `segments` veya `smooth`; `segments` 1-50; renkler `fill`, `empty`, `border`; `reverse` sağdan doldurur, `hide-full` doluyken gizler (hava için varsayılan), `creative: true` yaratıcı ve izleyici modunda da gösterir.
- `text`: diğer HUD yazılarıyla aynı etiketli MiniMessage. Yazdırılabilir ASCII ve Türkçe harfleri içerir; diğer karakterler `?` olur, `<glyph:>` burada kullanılamaz.
- `image`: `assets/images/` altından PNG; `height` ile ölçeklenir, `frames` alt alta dizilmiş kareler.
- Her öğe `when`, `hidden: true` ve `animation` (`frames`, `blink` veya `sway`; `period` tick, `distance`, `play`) alır.
- `/vibecore hud element <show|hide|toggle> <öğe> [oyuncu]` (`vibecore.hud.element`) ve `/vibecore hud anim <play|pause|restart> <öğe> [oyuncu]` (`vibecore.hud.animation`); başkaları için ayrıca `vibecore.hud.others` gerekir. Seçimler `hud reset` veya çıkışa kadar sürer. Menüler ve imleç ekranları da aynısını yapabilir: `emit: {type: hud-element, element: logo, do: toggle}` ve `emit: {type: hud-animation, element: logo, do: pause}`. Yönetim merkezinin HUD sayfasında hepsi vardır.

`assets/pack.yml` içinde isteğe bağlı paket ayarları:

```yaml
hud:
  anchoring: shader            # veya fixed: shader yok, konumlar aşağıdaki ekranı varsayar
  assumed-screen: {width: 480, height: 270}
  carrier-color: white         # bu boss bar rengi görünmez olur
  hide-vanilla: [health, food, armor, air, experience]
  crosshair: cross             # vanilla, none, dot, cross, circle veya {image: aim.png}
```

Vanilla bir parça yalnızca aynı değeri gösteren bir öğe barı varsa gizlenir.

**Gerçek sınırlar:**

- Sunucu oyuncunun pencere boyutunu ve GUI ölçeğini bilmez. `anchoring: shader` ile her öğeyi istemci gerçek ekranına yerleştirir; köşeler her GUI ölçeğinde ve ultrawide ekranlarda köşede kalır. Boyutlar GUI pikselidir: büyük GUI ölçeğinde öğeler büyük görünür ve üst üste binebilir; küçük pencerede kaydırılmış öğeler birbirine girebilir.
- Shader, vanilla `rendertype_text` köşe shader'ının yerini alır. Shader modları (Iris, OptiFine shader paketleri) veya aynı dosyayı taşıyan başka bir paket onu ezebilir; öğeler o zaman ekran dışında kalır. Orada `anchoring: fixed` kullanın: yalnızca varsayılan ekran boyutunda tam doğrudur ve en üstteki birkaç piksele çıkamaz.
- Öğeler görünmez bir boss bar'ın adında taşınır. Taşıyıcı renkteki diğer boss bar'lar da görünmez olur; başka bir eklentinin daha önce gösterdiği boss bar öğeleri 19 piksel aşağı iter.
- Gizlenen vanilla parçaları, paketi yükleyen herkes için gizlidir; öğeniz gizliyken veya `hud` modülü kapalıyken de. İstemci paketi reddettiğini veya yükleyemediğini bildirmedikçe (ve Bedrock değilse) öğeler gönderilir; paketi girişte dağıtın: paketi hiç almamış istemci eksik karakter kutuları gösterir. Paketi olmayan oyuncular vanilla HUD'u görür. Binek kalpleri ve zıplama barı kalır. `experience` gizliyken seviye sayısını yalnızca shader kaldırır.
- Nişangâh vanilla'nın ters renk karışımını korur; rengi arkasındaki dünyaya göre değişir.

### Hologramlar

`modules.hologram: true` ile açılır. Tasarımlar `holograms/` klasöründeki YAML dosyalarıdır: süreli metin slaytları, billboard, görüş mesafesi, ölçek, gölge, arka plan ve isteğe bağlı izleyiciye özel `visible` koşulu. `/vibecore hologram place <tasarım>` ile yerleştirilir; bir tasarım birçok kez yerleştirilebilir ve tasarım değişince bütün yerleşimler güncellenir. Her izleyici yalnız kendisinin görebildiği ayrı bir metin görüntüsü alır, böylece kimse başkasının değerlerini görmez. Görüntüler dünyaya kaydedilmez; yalnız yüklü chunk'larda izleyicinin yakınında var olur. Yerleşimler `data/holograms.txt` dosyasında tekrar kullanılmayan `h1`, `h2`… kimlikleriyle tutulur.

#### Eşya ve blok satırları

Metin satırlarına `item: {material: diamond, scale: 0.55, spin: 90}` veya `block: {data: "minecraft:oak_log[axis=x]", scale: 0.4}` ekleyin. Eşya satırları `item-model` ve `custom-model-data` alanlarını da kabul eder. Satırlar her izleyiciye ayrı gösterilir ve animasyonla hareket eder. Örnek: `/vibecore hologram place media`.

#### Animasyon

Bir tasarımı hareket ettirmek için `animation` bölümü ekleyin. Sunucu her parça için tek bir dönüşüm gönderir, aradaki akıcılığı istemci sağlar; bu yüzden akıcı bir animasyon izleyici başına saniyede birkaç güncellemeye mal olur (tüm sunucu için tick başına en çok 40 güncelleme; fazlası kuyruğa alınmaz, atlanır). Tüm izleyiciler aynı saati paylaşır.

```yaml
animation:            # hazır ayar
  preset: float       # float, spin, pulse, bounce veya sway
  amplitude: 0.12     # blok (float, bounce), periyot başına derece (spin, sway), ölçek değişimi (pulse)
  period: 3           # çevrim süresi (saniye), en az 0.25
  phase: 0.5          # saniye; farklı fazlı yerleşimler aynı anda hareket etmez
  loop: true          # true, false (bir kez oynar ve durur) veya ping-pong
```

Bunun yerine en çok 64 anahtar kare (mutlak pozlar, kesin artan zamanlar) verilebilir: `time` (saniye, en çok 3600), `x`, `y`, `z` (blok, en çok 16), `scale` (0.05 - 8, tasarım ölçeğiyle çarpılır), `yaw`, `pitch`, `roll` (derece, en çok 3600) ve sonraki kareye giden yolu belirten `easing` (`linear`, `ease-in`, `ease-out`, `ease-in-out`, `step`). Ya hazır ayar ya anahtar kare kullanın, ikisini birden değil. Geçersiz değerler yoluyla birlikte bildirilir ve tasarım yüklenmez. Paketle gelen `animated` ve `keyframes` tasarımları örnektir.

#### Yerleştirme asası

`/vibecore hologram wand` işaretli bir eşya verir (`vibecore.hologram.wand` gerekir, her kullanımda yeniden denetlenir). Elde tutulurken blok kırma, koyma, saldırı ve varlıkla etkileşim iptal edilir.

- Bloğa sağ tık: seçili tasarımı o yüzün üstüne (veya yan yüze bitişik) yerleştirir.
- Sol tık: 8 blok içindeki en yakın yerleşimi seçer; kimliği action bar'da görünür.
- Eğilip fare tekerleği: seçili yerleşimi 0,1 blok yukarı veya aşağı taşır.
- Eğilip havaya sağ tık: sonraki tasarımı seçer.
- `/vibecore hologram undo` son 10 yerleşim değişikliğinizi (yerleştirme, taşıma, silme) geri alır. Geçmiş yalnız bellekte tutulur ve oyundan çıkınca silinir. Her değişiklik yerleşim deposundan geçer ve atomik olarak kaydedilir.

### Rütbe rozetleri

`modules.badge: true` ile açılır (resimler için `modules.pack: true` de gerekir). `badges/` klasöründeki bir rozetin adı, açıklaması ve ya `assets/pack.yml` içindeki bir `glyph`'i ya da VibeCore'un sizin için çizdiği bir `style` bölümü vardır (`vip`, `mvp` ve `staff` ilk kurulumda yazılır):

```yaml
schema-version: 1
name: "<gold>VIP"
style:
  text: "★ VIP"        # en fazla 16: büyük harf, rakam, noktalama, Türkçe harfler, ★ ♦ ♥ ✔
  preset: gold         # gold, diamond, emerald, ruby, amethyst, iron, dark
```

Bir style şunları değiştirebilir: `background` ve `text-color` (tek `"#RRGGBB"`/`"#RRGGBBAA"` renk, gradyan için iki renk veya `none`), `gradient` (`vertical` satır satır veya `horizontal`), `border` ve `shadow` (renk veya `none`), `highlight`, `rounded`, `icon` (`assets/images/` içinden en fazla 16x9 PNG), `padding` (1-6), `spacing` (0-3), `height` ve `ascent`. Resimler 11 piksel yüksekliğindedir; pikseller keskin kalsın diye `height: 11` bırakın. Paket derlemesi `badge_<dosya adı>` glyph'ini ekler (`<glyph:badge_vip>`) ve büyütülmüş bir kopyayı `packs/badges/` klasörüne yazar. `/vibecore badge list [arama]` rozetleri kimlik veya ada göre bulur (Türkçe noktalı ve noktasız i iki yönde de eşleşir); `/vibecore badge preview <rozet>` karakteri, `XXXX` kaçışını, kod noktasını ve `<glyph:id>` etiketini tıklayıp kopyalanabilir biçimde gösterir. `%vibecore_badge_vip%` (PlaceholderAPI genişlemesiyle) karakteri ön ek olarak verir; başka eklentilerin metinlerinde yalnız `assets/pack.yml` içinde `default-font: true` ile görünür (bkz. Kaynak paketi). Rozet yalnız bir resimdir; hiçbir yetki veya grup vermez.

#### Katmanlar ve çizim

Yukarıdakilere ek olarak bir style `width` (en az genişlik, içerik ortalanır), `left-spacing` (resmin önündeki boş piksel), `hue` (-180 ile 180) ve `codepoint` (`"U+E900"`, glyph'in sabit karakteri) alır. `ascent` taban çizgisidir: resmin kaç pikseli yazı satırının üstünde kalır.

`layers` verilirse neyin hangi sırayla, `width` x `rows` piksellik tuvale (rows 4-32, varsayılan 11) çizileceğini siz belirlersiniz:

```yaml
style:
  text: VIP
  preset: gold
  width: 30
  layers:
    - {type: frame}
    - {type: highlight}
    - {type: shadow}
    - {type: text}
    - type: painting
      opacity: 0.8
      ops:
        - {mirror: horizontal}
        - {pencil: [[2, 2], [3, 3]], color: "#ffffff"}
```

Katman türleri `frame`, `highlight`, `shadow`, `text`, `icon`, `image` (en fazla 256x32 PNG) ve `painting`; hepsi `visible`, `opacity`, `x`, `y` alır ve kendi rengi yoksa style renklerini kullanır (en fazla 16 katman). Listedeki sırayı değiştirmek veya girdiyi kopyalamak katmanı taşır veya çoğaltır.

Çizim katmanı `ops` işlemlerini sırayla uygular (en fazla 256): `pencil` (noktalar çizgiyle birleşir; `brush` 1-8, `pixel-perfect`), `erase`, `line: [x1, y1, x2, y2]`, `rect` ve `ellipse: [x, y, genişlik, yükseklik]` (`filled`), `fill: [x, y]`, `shade` (noktalar veya `selection`, `amount` -1..1), `select` (`{rect: [...]}`, kement için `{polygon: [...]}`, sihirli değnek için `{wand: [x, y]}`, `none`), `move: [dx, dy]`, `mirror` (`horizontal`, `vertical`, `both`, `none`). `color` bir renk, `none` (siler) veya çizilmiş bir pikselden renk alan `"at:x,y"` olur. Seçim, sonraki işlemlerin değiştirebileceği alanı sınırlar. Bunlar piksel editörü araçlarının dosya biçimindeki karşılıklarıdır; grafik editör yoktur.

### Kaynak paketi

`modules.pack: true` ile açılır. İçerik `plugins/VibeCore/assets/pack.yml` dosyasında tanımlanır, PNG dosyaları `assets/images/` klasörüne konur. `/vibecore pack build` bütün dosyaları doğrular ve Java Edition 1.21.4 için (paket biçimi 46) `packs/vibecore-java.zip` dosyasını SHA-1 değeriyle yazar. Glyph'ler kendi `vibecore:glyphs` fontunu oluşturur; menüler bunları `<glyph:coin>` ile gösterir. VibeCore'un kendi menü ve metinleri için başka bir şey gerekmez. Item'lar `model: vibecore:ruby` (veya kısaca `model: ruby`) olur. Aynı girdi her zaman aynı dosyayı üretir; bir glyph karakterini korur ve silinen glyph'in karakteri başka birine verilmez. Başarısız derleme önceki paketi yerinde bırakır.

#### Varsayılan font (isteğe bağlı)

Pakete eklenen karakterleri `minecraft:default` fontuna da katmak için `assets/pack.yml` içinde `default-font: true` yapıp paketi yeniden derleyin. Rozetler ve glyph'ler o zaman başka eklentilerin yazdığı metinlerde de (sohbet, tab, isim etiketi), örneğin `%vibecore_badge_vip%` ile görünür. Varsayılan olarak kapalıdır, çünkü bir bedeli vardır: paket özeti değişir, istemciler paketi yeniden indirir ve `minecraft:default` diğer tüm paketlerin provider'larıyla birleşir; iki pakette aynı kod noktası varsa resimlerden yalnız biri görünür.

#### Sabit karakterler ve çizim kaynakları

Başka bir yapılandırma belirli bir karakter bekliyorsa glyph'e `codepoint: "U+E900"` (özel kullanım alanı U+E200-U+F8FF; altındaki karakterleri Bedrock kendi sembolleri için kullanır) verin; `source: "yazar, lisans, adres"` görselin nereden geldiğini kaydeder ve paketteki `vibecore-mapping.txt` içinde listelenir. Rozet dosyaları da aynı `source` anahtarını alır.

#### Başka paketleri birleştirme

Diğer Java kaynak paketlerini `assets/packs/` klasörüne koyup listeleyin:

```yaml
merge:
  - {file: other.zip, license: "CC BY 4.0, by Someone"}
merge-conflicts: reject     # veya keep-first
```

Font dosyaları provider listeleri eklenerek birleşir (önce VibeCore, sonra liste sırası), hiçbir font ezilmez; yeni glyph'ler içeri alınan paketlerin kullandığı özel kullanım karakterlerinden kaçınır. İçeriği farklı başka bir yol veya bir fontta iki kez tanımlanan karakter çakışmadır: varsayılan olarak derleme reddedilir ve çakışmalar adlarıyla bildirilir; `keep-first` önceki dosyayı tutar ve her çakışmayı konsola ve `vibecore-mapping.txt` dosyasına, her paketin özeti ve belirtilen lisansıyla birlikte yazar. Lisans dosyaları `licenses/<paket>/` altına kopyalanır. `item` override'ları birleştirilmez, `overlays` veya `filter` bölümlü paketler reddedilir; yalnız yeniden dağıtma hakkınız olan paketleri ekleyin. Sınırlar: 8 paket, her biri 32 MiB, açılmış 128 MiB.

Başka bir paket eklentisi `packs/vibecore-java.zip` dosyasını kendisi de dağıtabilir; o durumda `pack.send-on-join` kapalı kalsın. Sohbet, tab ve isim etiketi eklentileri `%vibecore_badge_<kimlik>%` ve `%vibecore_glyph_<kimlik>%` placeholder'larını kullanır (`default-font: true` ile).

#### Slot vurgusu

`slot-highlight: none` istemcinin üzerine gelme vurgusunu gizler, `"#ffd70080"` gibi bir renk boyar, `{back: a.png, front: b.png}` (24x24) değiştirir. Bu bir istemci dokusudur; paket yüklüyken tek tek menü veya slotlara değil **bütün** envanter ekranlarına uygulanır: sunucuya farenin hangi slotta olduğu bildirilmez. Anahtar yazılmazsa vanilla vurgu ve paket değişmez.

#### Tasarım geçmişi

Rozet dosyalarını, `assets/pack.yml` dosyasını veya `assets/images/` klasörünü değiştiren her başarılı derleme `data/history/` altında saklanır (en fazla 50 sürüm, 64 MiB). `/vibecore pack undo`, `redo` ve `revert <numara>` bu dosyaları geri yükleyip yeniden yükleme yapar; henüz derlenmemiş düzenlemeler önce saklanır. `pack history` listeler (yetki `vibecore.pack.history`). Birleştirilen paketler geçmişe dahil değildir.

#### Ekran arka planları ve ikonlar

İlk kurulumda yazılan `assets/pack.yml` dört çizilmiş sandık paneli tanımlar: `panel3`, `panel6` (koyu) ve `light3`, `light6`. Bir menüye, mağazaya veya `shops/hub.yml` dosyasına `background: panel6` ekleyin, `/vibecore reload` çalıştırın ve derlenen paketi sunun:

```yaml
backgrounds:
  panel6: {rows: 6, theme: dark}                       # çizilir; fill, border ve slot "#RRGGBB" veya "#RRGGBBAA" alır
  vault: {image: vault.png, ascent: 13, offset-x: -8}  # kendi resminiz, en fazla 256x256; bunlar varsayılanlardır
```

- Arka plan başlığın arkasına çizilir; başlık yerinde kalır. Koyu çizilmiş panelde rengi yazılmamış başlık beyaz yazılır ve istemcinin "Envanter" yazısı açık renkli bir şerit sayesinde okunur kalır. Arka planlı mağazada `filler` yazılmadıkça çerçeve olmaz.
- Menü item'ı, state, sayfa girdisi, mağaza girdisi veya mağaza kategorisinde `model: ruby` paket item'ını gösterir (`assets/pack.yml` ile denetlenir). `model: invisible` ve `hide-tooltip: true`, arka plana çizilmiş düğmeler için boş görünen tıklama alanı yapar.
- `<space:-8>` VibeCore metinlerinde sonraki yazıyı o kadar piksel kaydırır. Bu ve `model: invisible` için pakette en az bir arka plan olmalıdır.
- Sunucu güncellemesi kendiliğinden arka plan veya rozet eklemez; paketiniz olduğu gibi kalır, kullanmak için tanımlayın.
- İstemcisi paketi reddettiğini veya yükleyemediğini bildiren oyuncular düz başlık görür. VibeCore'un paket sunmadığı oyuncuların pakete sahip olduğu varsayılır (`server.properties` veya başka bir eklentiyle dağıtabilirsiniz).
- Başlığında arka plan veya glyph olan sayfalı ekran, sayfa değişince yeniden açılır; çünkü sunucu açık envanterin başlığını yalnız varsayılan fontla değiştirebilir.

Paketi dağıtmak için her derlemeden sonra `packs/vibecore-java.zip` dosyasını kontrol ettiğin bir HTTPS adresine yükle ve `config.yml` içindeki `pack.url` değerini ayarla; istemci dosyayı derlemenin SHA-1 değeriyle doğrular. `pack.send-on-join` girişte, `/vibecore pack send [oyuncu|*]` istendiğinde sunar. `pack.on-decline` reddeden veya yükleyemeyen oyuncunun kalmasını (`keep`) ya da atılmasını (`kick`) belirler; paket döngü halinde tekrar sunulmaz.

Yüklemek yerine paketi VibeCore da barındırabilir: `pack.host` (varsayılan kapalı, yalnız JDK). `pack.host.enabled: true` yap, `port` değerini (varsayılan 8163) güvenlik duvarında aç ve `public-url` değerine oyuncuların eriştiği adresi yaz, örneğin `http://play.example.com:8163`. `pack.url` boşken oyuncular otomatik olarak `<public-url>/<sha1>.zip` adresine yönlendirilir; yeniden derleme yeni özetine anında geçer (eskisi 404 döner). Sunucu yalnız güncel paketi, GET ve HEAD ile, tam SHA-1 yolunda sunar; diğer her yol 404, diğer her yöntem 405 döner ve istekten hiçbir dosya yolu alınmaz. Her istemci adresi dakikada `requests-per-minute` (varsayılan 30, sonrası 429) ile sınırlıdır, aynı anda en fazla `max-concurrent` (8) indirme gönderilir, sonraki oyuncular sıra bekler (bunun sekiz katını, en az 64 işlenen ve 64 bekleyeni aşan bağlantılar düşürülür), on saniyede tamamlanmayan istek kapatılır, yavaş aktarımlar `request-timeout-seconds` sonra kesilir. Aynı IPv6 /64 ağındaki adresler tek istemci sayılır. Port doluysa paket modülü sorunu bildirir, VibeCore'un geri kalanı çalışmaya devam eder; `/vibecore pack status` dinlenen adresi, sunulan özeti ve istek sayılarını gösterir. Genel (herkese açık) bir adres aynı anda en fazla `max-concurrent` değerinin yarısı (en az 2) kadar indirme yapabilir; loopback ve özel ağ adresleri bu sınırdan muaftır. Ters vekil arkasında `127.0.0.1` adresine bağlan; adres başına sınır bu durumda vekilin adresini görür.

**Herkese açık sunucular dahili barındırmaya güvenmemeli.** Bir bağlantı selinin tüketebileceğini sınırlar (yukarıdaki sınırı aşan bağlantılar hemen kapatılır), ancak istekleri ulaşmadan istemcileri ayırt edemez; yeterince bağlantı tutan biri oyuncuların indirmesini engelleyebilir. Paketi harici bir barındırıcıya veya CDN'e yükleyip `pack.url` ayarla ya da `pack.host` önüne kendi bağlantı sınırları olan bir ters vekil koy.

### Bedrock oyuncuları (deneysel)

VibeCore'un Floodgate veya Geyser'a zorunlu bağımlılığı yoktur. Bu sunucuda [Floodgate](https://geysermc.org/wiki/floodgate/) kuruluysa ve `modules.bedrock: true` ise, onunla bağlanan oyuncular menüleri, mağazaları, imleç ekranlarını ve yönetim merkezini form olarak görür; izin ve işlem denetimleri Java oyuncularıyla aynıdır. HUD öğeleri action bar'a yazılır; hologramlar gösterilmez.

`modules.pack: true` ise her derleme `plugins/VibeCore/packs/bedrock/` klasörüne bir Bedrock paketi ve Geyser eşya eşlemeleri de yazar. Bunları Geyser'ın `packs` ve `custom_mappings` klasörlerine kopyalayın veya `bedrock.copy-to-geyser: true` yapın. Bedrock oyuncuları paket karakterlerini yalnız paket onlardaysa görür, aksi halde düz metin görür.

Paket ve formlar Geyser 2.10.1 üzerinden bir Bedrock protokol istemcisiyle denendi; Bedrock cihazında denenmedi. Ayrıntılar ve sınırlar: [docs/BEDROCK.md](docs/BEDROCK.md) (İngilizce).

### Editör (deneysel)

Varsayılan olarak kapalıdır (`modules.editor`). Tasarım dosyaları üzerinde bir taslakta çalışır, farkı görür, uygular ve geri alırsınız. `/vibecore editor` için `vibecore.editor.use`; taslak oluşturmak ve düzenlemek için `vibecore.editor.edit`, uygulamak ve geri almak için `vibecore.editor.apply`, başkasının taslağı için `vibecore.editor.admin` gerekir (hepsi varsayılan olarak operatörlerde). Ayrıntılı kılavuz (İngilizce): [docs/EDITOR.md](docs/EDITOR.md).

#### Çevrimdışı web editörü

Tek bir HTML dosyası, `plugins/VibeCore/web-editor/index.html` ([docs/web-editor/index.html](docs/web-editor/index.html) olarak da depoda), menüleri, imleç ekranlarını, hologramları, HUD öğelerini, rozetleri ve küçük dokuları ağ erişimi olmadan tarayıcıda düzenler. Ürettiği tasarım kodu veya dosyalar `/vibecore editor import` ile alınır ve yalnız taslak oluşturur. Kılavuz (İngilizce): [docs/WEB-EDITOR.md](docs/WEB-EDITOR.md).

### Mağaza teslimatı

Bir web mağazasının eklentisi satın alımları `vibecore deliver <işlem> <oyuncu> <paket>` konsol komutuyla teslim edebilir: ödüller `stores.yml` içinde tanımlanır, bir işlem bir kez verilir, çevrimdışı oyuncular girişte alır ve `deliver refund <işlem>` geri alınabilir ödülleri geri alır. Web dinleyicisi, gizli anahtar ve ödeme verisi yoktur. Yetkiler: `vibecore.deliver` (yalnız konsol), `vibecore.deliver.view`. Kılavuz (İngilizce): [docs/STORE.md](docs/STORE.md).

### Lisans

VibeCore'un bakımını `siberanka` yapar; [VibeCore License](LICENSE) ile, yani ek koşullarla birlikte PolyForm Noncommercial License 1.0.0 ile lisanslanmıştır (özeti [NOTICE](NOTICE) içindedir):

- VibeCore'u yönettiğiniz veya işlettiğiniz her sunucuda ve ağda derleyebilir, kurabilir, değiştirebilir ve çalıştırabilirsiniz; para kazanan sunucular ve ağlar (mağaza, rütbeler, abonelikler, bağışlar, reklam) da buna dahildir.
- İnceleyebilir; kopyalarını ve değiştirilmiş sürümlerini LICENSE ve NOTICE ile birlikte ücretsiz paylaşabilirsiniz.
- Satamazsınız: ne VibeCore'u ne bir kopyasını, değiştirilmiş bir sürümünü, bir fork'unu, adı değiştirilmiş bir kopyasını veya kaynak kodunun herhangi bir parçasını; ne ücretli bir paketin veya sunucu kurulumunun parçası olarak ne de değerini esas olarak ondan alan ücretli bir ürün veya hizmet olarak.
- VibeCore'un herhangi bir parçasını, tek bir kod bloğu bile olsa, kopyalar, alıntılar veya uyarlarsanız okuyanların gördüğü yerde kaynak gösterin: VibeCore'u ve siberanka'yı adlandırın, bu depoya bağlantı verin ve değiştirip değiştirmediğinizi belirtin; örneğin `Adapted from VibeCore by siberanka (https://github.com/siberanka/VibeCore), VibeCore License.`

Bu koşulların ötesindeki her şey siberanka'dan ayrı ve yazılı bir lisans gerektirir.

Minecraft, Mojang, Microsoft ve Paper adları ilgili sahiplerine aittir ve herhangi bir bağlılığı değil, uyumluluk hedeflerini belirtir.
