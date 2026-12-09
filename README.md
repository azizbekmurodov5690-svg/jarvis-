# Jarvis Launcher

Telefonning bosh ekrani sifatida ishlaydigan Jarvis.

- Yuqorida: Jarvis (animatsiyali “ko‘z”, yozish va mikrofon)
- Pastda: telefondagi barcha ilovalar (4 ustunli to‘r)
- Ilovalar tepasida yarim oy (☾) bor — uni **pastga tortsangiz** ilovalar pastga tushadi va Jarvis kengayadi (suhbat oynasi ochiladi). Tepaga tortsangiz yoki Home bosilsa, joyiga qaytadi.
- Ilovani uzoq bosish: “Ilova haqida” / “O‘chirish”

## Jarvis nimalarni tushunadi

| Aytasiz / yozasiz | Natija |
|---|---|
| `telegram och`, `open youtube`, `открой камера` | ilovani ochadi |
| `soat nechi`, `bugun sana` | vaqt / sana |
| `batareya` | zaryad darajasi |
| `fonar yoq` / `fonar ochir` | chiroqni boshqaradi |
| `wifi`, `bluetooth`, `sozlamalar` | sozlamalarni ochadi |
| `qidir <so‘z>` | Google'da qidiradi |
| `qo‘ng‘iroq +998901234567` | raqamni teradi |
| `yordam` | ro‘yxatni ko‘rsatadi |

Ovozli kiritish Google ovoz xizmatidan foydalanadi (telefonda Google ilovasi bo‘lishi kerak).

## APK ni kompyuterga hech narsa o‘rnatmasdan olish (GitHub orqali)

1. github.com da bo‘sh repo oching va shu papkadagi hamma fayllarni (`.github` papkasi bilan) yuklang.
2. Repo → **Actions** bo‘limi → “APK yig‘ish” o‘zi ishga tushadi (3–5 daqiqa).
3. Tugagach ichiga kiring → pastdagi **Jarvis-APK** ni yuklab oling → zip ichida `app-debug.apk`.
4. APK ni telefonlarga yuboring, o‘rnatib, Home → Jarvis → “Doim” ni tanlang.

## Yig‘ish va o‘rnatish (terminal)

Bir martalik tayyorgarlik:

1. **JDK 17** o‘rnating.
2. **Android command-line tools**ni yuklab oling (developer.android.com/studio#command-tools) va `ANDROID_HOME` ni belgilang, so‘ng:
   ```
   sdkmanager --licenses
   sdkmanager "platform-tools" "platforms;android-34" "build-tools;34.0.0"
   ```
3. **Gradle** o‘rnating (macOS: `brew install gradle`, Linux/Windows: sdkman yoki gradle.org). Keyin loyiha papkasida bir marta:
   ```
   gradle wrapper --gradle-version 8.7
   ```
4. Telefonda: Sozlamalar → Telefon haqida → “Build raqami”ni 7 marta bosing → Dasturchi parametrlari → **USB debugging** yoqing. Kabel bilan ulang.

Keyin:

```
./build.sh
```

Skript yig‘adi, telefonga o‘rnatadi va bosh ekran qilishga urinadi. Agar avtomatik bo‘lmasa: telefonda **Home** tugmasini bosing → **Jarvis** → **Doim**. (Yoki Sozlamalar → Ilovalar → Standart ilovalar → Bosh ekran ilovasi → Jarvis.)

APK joyi: `app/build/outputs/apk/debug/app-debug.apk`. Uni boshqalarga yuborsangiz, ular ham o‘rnatib, Home sifatida tanlashlari mumkin (“noma’lum manbalardan o‘rnatish”ga ruxsat berish kerak bo‘ladi).

Eski bosh ekranga qaytish: Sozlamalar → Standart ilovalar → Bosh ekran ilovasi → avvalgisini tanlang.

## Fayllar

- `app/src/main/java/com/jarvis/launcher/MainActivity.kt` — ekran, yarim oy tortish, ilovalar to‘ri
- `app/src/main/java/com/jarvis/launcher/JarvisEngine.kt` — Jarvis buyruqlari
- `app/src/main/java/com/jarvis/launcher/Views.kt` — Jarvis “ko‘zi” va yarim oy
- `app/src/main/AndroidManifest.xml` — Home ilovasi sifatida ro‘yxatdan o‘tish
