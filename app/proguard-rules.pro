# atmeo – R8-Regeln
# Eigener Code bleibt vollständig erhalten (Widgets, Worker und Receiver werden teils per Name gestartet).
# Verkleinert werden nur ungenutzte Teile der Bibliotheken (vor allem die große Icon-Sammlung).
-keep class health.athletedata.app.** { *; }
# Für lesbare Absturzberichte: Dateinamen und Zeilennummern behalten
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
# OkHttp: optionale Plattform-Klassen fehlen auf Android, Warnung ist harmlos
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
