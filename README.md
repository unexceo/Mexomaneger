# Mexo File Opener v1

Ek hi app jo phone ki lagbhag har common file app ke andar kholta hai.

## Kya-kya khulta hai
- Video/Audio: MP4, MKV, MOV, WebM, AVI, 3GP, MP3, FLAC, WAV, OGG, AAC (phone ke codec par nirbhar)
- Photo: JPG, PNG, WEBP, GIF, BMP, SVG, HEIC (phone par nirbhar)
- Archive: ZIP, 7Z, RAR, TAR, TAR.GZ, TAR.BZ2, TAR.XZ, GZ, BZ2, XZ — list + tap karke ek file nikaal kar kholo, ya sab extract karo
- PDF: page-by-page viewer
- Text: TXT, CSV (table jaisa), JSON, XML, HTML, MD, LOG, SRT, code files — badi file hisso me khulti hai
- Office: DOCX, XLSX, PPTX ka text/content (design/formatting nahi)
- APK: package, version, size info
- Baaki sab: "Dusri app se kholo" fallback

## Build (GitHub Actions)
1. GitHub par naya repo banao, naam: `mexo-file-opener`
2. Is project ki saari files repo ke ROOT par upload karo (extract karke, zip aise hi nahi)
3. Actions apne aap chalega — green hone par Artifacts se `MexoFileOpener-APK` download karo
4. APK install karo, app kholkar Permission button se All Files Access do

## Note
- Password wale / encrypted archive nahi khulenge.
- Kuch video codec (jaise kuch AVI/WMV) har phone par nahi chalte — unke liye fallback wala raasta hai.
