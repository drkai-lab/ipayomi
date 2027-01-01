// Copyright 2026 AppWizz Kai
// Licensed under the MIT License.
// Java port of ipayomi's ipa.py (mora-based IPA -> kana conversion).
package jp.kai.ipayomi;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Ipa {
    public static final class Phrase {
        public final String kana;
        public final int pauseMs;
        public final String koe;
        Phrase(String kana, int pauseMs, String koe) {
            this.kana = kana; this.pauseMs = pauseMs; this.koe = koe;
        }
    }

    private static final Map<Character, Character> VOWELS = new HashMap<>();
    private static final Map<Character, String> VOWEL_KANA = new HashMap<>();
    private static final Map<String, String[]> ROWS = new HashMap<>();
    private static final Map<String, String> CONSONANTS = new HashMap<>();

    static {
        String[][] vowels = {
            {"aɑɐʌəɜæ", "a"}, {"iɪyʏ", "i"}, {"ɯuʊɨʉ", "u"},
            {"eɛøœ", "e"}, {"oɔɵ", "o"},
        };
        for (String[] v : vowels)
            for (char c : v[0].toCharArray()) VOWELS.put(c, v[1].charAt(0));
        VOWEL_KANA.put('a', "あ"); VOWEL_KANA.put('i', "い");
        VOWEL_KANA.put('u', "う"); VOWEL_KANA.put('e', "え");
        VOWEL_KANA.put('o', "お");
        String[][] rows = {
            {"", "あいうえお"}, {"k", "かきくけこ"}, {"g", "がぎぐげご"},
            {"s", "さしすせそ"}, {"z", "ざじずぜぞ"}, {"t", "たちつてと"},
            {"d", "だぢづでど"}, {"n", "なにぬねの"}, {"h", "はひふへほ"},
            {"b", "ばびぶべぼ"}, {"p", "ぱぴぷぺぽ"}, {"m", "まみむめも"},
            {"r", "らりるれろ"},
            {"ky", "きゃききゅきぇきょ"}, {"gy", "ぎゃぎぎゅぎぇぎょ"},
            {"sh", "しゃししゅしぇしょ"}, {"zh", "じゃじじゅじぇじょ"},
            {"ch", "ちゃちちゅちぇちょ"}, {"ny", "にゃににゅにぇにょ"},
            {"hy", "ひゃひひゅひぇひょ"}, {"by", "びゃびびゅびぇびょ"},
            {"py", "ぴゃぴぴゅぴぇぴょ"}, {"my", "みゃみみゅみぇみょ"},
            {"ry", "りゃりりゅりぇりょ"}, {"ts", "つぁつぃつつぇつぉ"},
            {"dz", "づぁづぃづづぇづぉ"}, {"f", "ふぁふぃふふぇふぉ"},
            {"v", "ヴァヴィヴヴェヴォ"}, {"kw", "くぁくぃくくぇくぉ"},
            {"gw", "ぐぁぐぃぐぐぇぐぉ"}, {"y", "やいゆいぇよ"},
            {"dy", "ぢゃぢぢゅじぇぢょ"}, {"ty", "てゃてぃてゅてぇてょ"},
            {"sy", "すゃすぃすゅすぇすょ"}, {"zy", "ずゃずぃずゅずぇずょ"},
            {"hw", "ふぁふぃふふぇふぉ"}, {"w", "わうぃううぇを"},
        };
        for (String[] r : rows) ROWS.put(r[0], splitRow(r[1]));
        String[][] cons = {
            {"tɕ", "ch"}, {"dʑ", "zh"}, {"ts", "ts"}, {"dz", "dz"},
            {"ɕ", "sh"}, {"ʑ", "zh"}, {"ʃ", "sh"}, {"ʒ", "zh"},
            {"tʃ", "ch"}, {"dʒ", "zh"},
            {"k", "k"}, {"g", "g"}, {"ɡ", "g"}, {"s", "s"}, {"z", "z"},
            {"t", "t"}, {"d", "d"}, {"n", "n"}, {"h", "h"}, {"b", "b"},
            {"p", "p"}, {"m", "m"}, {"ɸ", "f"}, {"f", "f"}, {"v", "v"},
            {"β", "b"}, {"ç", "hy"}, {"ʝ", "y"}, {"j", "y"},
            {"ɾ", "r"}, {"r", "r"}, {"l", "r"}, {"ɹ", "r"}, {"ɺ", "r"},
            {"w", "w"}, {"ɰ", "w"}, {"θ", "s"}, {"ð", "z"}, {"x", "h"},
            {"ɣ", "g"}, {"χ", "h"}, {"ʁ", "r"}, {"ɦ", "h"}, {"ʔ", "Q"},
            {"ŋ", "g"},
        };
        for (String[] c : cons) CONSONANTS.put(c[0], c[1]);
    }

    private static String[] splitRow(String s) {
        List<String> out = new ArrayList<>();
        String small = "ぁぃぅぇぉゃゅょゎァィゥェォャュョヮ";
        for (int i = 0; i < s.length();) {
            if (i + 1 < s.length() && small.indexOf(s.charAt(i + 1)) >= 0) {
                out.add(s.substring(i, i + 2)); i += 2;
            } else { out.add(s.substring(i, i + 1)); i++; }
        }
        return out.toArray(new String[0]);
    }

    private static boolean isMark(char c) {
        int t = Character.getType(c);
        return t == Character.NON_SPACING_MARK
            || t == Character.COMBINING_SPACING_MARK
            || t == Character.ENCLOSING_MARK;
    }

    private static int skipMarks(String s, int i) {
        while (i < s.length() && isMark(s.charAt(i))) i++;
        return i;
    }

    private static String kanaFor(String cons, char vowel) {
        String[] row = ROWS.get(cons);
        if (row == null) row = ROWS.get(cons.substring(0, 1));
        return row["aiueo".indexOf(vowel)];
    }

    private static boolean nasalIsMoraic(String s, int i) {
        int j = skipMarks(s, i + 1);
        if (j < s.length() && s.charAt(j) == 'ʲ') j++;
        return !(j < s.length() && VOWELS.containsKey(s.charAt(j)));
    }

    public static List<Phrase> toPhrases(String text) {
        String s = text.trim();
        if (s.length() >= 2 && "/[".indexOf(s.charAt(0)) >= 0
                && "/]".indexOf(s.charAt(s.length() - 1)) >= 0)
            s = s.substring(1, s.length() - 1);
        s = Normalizer.normalize(s, Normalizer.Form.NFC)
                .replace("͡", "").replace("͜", "").replace("·", "");
        List<Phrase> phrases = new ArrayList<>();
        List<String> moras = new ArrayList<>();
        List<Character> moraVowels = new ArrayList<>();
        List<String> koe = new ArrayList<>();
        int i = 0, n = s.length();
        while (i < n) {
            char ch = s.charAt(i);
            if (ch == ' ' || ch == '\t' || ch == '\n') {
                flush(phrases, moras, moraVowels, koe, 120, "/"); i++; continue;
            }
            if (ch == ',' || ch == '、') {
                flush(phrases, moras, moraVowels, koe, 280, "、"); i++; continue;
            }
            if (ch == '.' && i + 1 < n && " \t\n".indexOf(s.charAt(i + 1)) < 0) {
                i++; continue;
            }
            if (".。!！".indexOf(ch) >= 0) {
                flush(phrases, moras, moraVowels, koe, 450, "。"); i++; continue;
            }
            if (ch == '?' || ch == '？') {
                flush(phrases, moras, moraVowels, koe, 450, "？"); i++; continue;
            }
            if (ch == '|' || ch == '‖') {
                flush(phrases, moras, moraVowels, koe, 200, "/"); i++; continue;
            }
            if (ch == 'ˈ' || ch == 'ˌ') {
                flush(phrases, moras, moraVowels, koe, 60, "/"); i++; continue;
            }
            if (ch == 'ꜜ') {
                if (!koe.isEmpty() && !koe.get(koe.size() - 1).endsWith("'"))
                    koe.set(koe.size() - 1, koe.get(koe.size() - 1) + "'");
                i++; continue;
            }
            if ("/[]()".indexOf(ch) >= 0) { i++; continue; }
            if (ch == 'ɴ' || ch == 'N'
                    || ("mnŋ".indexOf(ch) >= 0 && nasalIsMoraic(s, i))) {
                if (i + 1 < n && s.charAt(i + 1) == 'ʲ' && (ch == 'n' || ch == 'm')) {
                    String kana = ch == 'n' ? "に" : "み";
                    moras.add(kana); moraVowels.add('i'); koe.add(kana);
                    i = skipMarks(s, i + 2); continue;
                }
                moras.add("ん"); moraVowels.add('\0'); koe.add("ん");
                i = skipMarks(s, i + 1); continue;
            }
            String cons = null; int consumed = 0;
            for (int len = 2; len >= 1 && cons == null; len--) {
                if (i + len <= n) {
                    String cand = s.substring(i, i + len);
                    if (CONSONANTS.containsKey(cand)) {
                        cons = CONSONANTS.get(cand); consumed = len;
                    }
                }
            }
            if (cons != null) {
                int j = skipMarks(s, i + consumed);
                boolean geminate = false;
                if (j < n && (s.charAt(j) == 'ː' || s.charAt(j) == 'ˑ')) {
                    geminate = true; j++;
                } else if (j + consumed <= n
                        && s.substring(j, j + consumed).equals(s.substring(i, i + consumed))
                        && !cons.equals("Q")) {
                    geminate = true; j += consumed;
                }
                if (j < n && s.charAt(j) == 'ʲ') {
                    if (ROWS.containsKey(cons + "y")) cons += "y";
                    j++;
                } else if (j < n && s.charAt(j) == 'ʷ') {
                    if (ROWS.containsKey(cons + "w")) cons += "w";
                    j++;
                }
                j = skipMarks(s, j);
                if (cons.equals("Q")) {
                    if (j < n && VOWELS.containsKey(s.charAt(j))) {
                        i = j;
                    } else {
                        moras.add("っ"); moraVowels.add('\0'); koe.add("っ");
                        i = j;
                    }
                    continue;
                }
                if (j < n && VOWELS.containsKey(s.charAt(j))) {
                    char vowel = VOWELS.get(s.charAt(j));
                    if (geminate) { moras.add("っ"); moraVowels.add('\0'); koe.add("っ"); }
                    String kana = kanaFor(cons, vowel);
                    moras.add(kana); moraVowels.add(vowel); koe.add(kana);
                    j = skipMarks(s, j + 1);
                    if (j < n && (s.charAt(j) == 'ː' || s.charAt(j) == 'ˑ')) {
                        moras.add("ー"); moraVowels.add(vowel); koe.add("ー"); j++;
                    }
                    i = j; continue;
                }
                if (geminate) { moras.add("っ"); moraVowels.add('\0'); koe.add("っ"); }
                char release = (cons.equals("sh") || cons.equals("zh")
                        || cons.equals("ch") || cons.equals("y")) ? 'i' : 'u';
                String kana = kanaFor(cons, release);
                moras.add(kana); moraVowels.add(release); koe.add(kana);
                i = j; continue;
            }
            if (VOWELS.containsKey(ch)) {
                char vowel = VOWELS.get(ch);
                int j = skipMarks(s, i + 1);
                boolean lng = j < n && (s.charAt(j) == 'ː' || s.charAt(j) == 'ˑ');
                if (lng) j++;
                if (!moraVowels.isEmpty()
                        && moraVowels.get(moraVowels.size() - 1) == vowel && !lng) {
                    moras.add("ー"); moraVowels.add(vowel); koe.add("ー");
                } else {
                    String kana = VOWEL_KANA.get(vowel);
                    moras.add(kana); moraVowels.add(vowel); koe.add(kana);
                    if (lng) { moras.add("ー"); moraVowels.add(vowel); koe.add("ー"); }
                }
                i = j; continue;
            }
            if (ch == 'ʲ' || ch == 'ʷ') {
                String kana = ch == 'ʲ' ? "い" : "う";
                moras.add(kana); moraVowels.add(ch == 'ʲ' ? 'i' : 'u'); koe.add(kana);
                i++; continue;
            }
            if (isMark(ch)) { i++; continue; }
            throw new IllegalArgumentException(
                    "unsupported IPA symbol '" + ch + "' at position " + i);
        }
        flush(phrases, moras, moraVowels, koe, 0, "。");
        if (phrases.isEmpty())
            throw new IllegalArgumentException("no readable IPA content");
        return phrases;
    }

    private static void flush(List<Phrase> phrases, List<String> moras,
            List<Character> moraVowels, List<String> koe, int pauseMs, String mark) {
        String kana = String.join("", moras);
        if (kana.endsWith("っ")) kana = kana.substring(0, kana.length() - 1);
        if (!kana.isEmpty()) {
            String k = String.join("", koe);
            if (k.endsWith("っ")) k = k.substring(0, k.length() - 1);
            phrases.add(new Phrase(kana, pauseMs, k + mark));
        }
        moras.clear(); moraVowels.clear(); koe.clear();
    }

    /** Inline {ipa:...} spans in otherwise plain Japanese text. */
    public static List<Phrase> textToPhrases(String text, boolean wholeIpa) {
        if (wholeIpa) return toPhrases(text);
        List<Phrase> out = new ArrayList<>();
        int pos = 0;
        while (pos < text.length()) {
            int start = text.indexOf("{ipa:", pos);
            if (start < 0) {
                addPlain(out, text.substring(pos)); break;
            }
            addPlain(out, text.substring(pos, start));
            int end = text.indexOf('}', start);
            if (end < 0) throw new IllegalArgumentException("unclosed {ipa: span");
            out.addAll(toPhrases(text.substring(start + 5, end)));
            pos = end + 1;
        }
        if (out.isEmpty()) throw new IllegalArgumentException("empty text");
        return out;
    }

    private static void addPlain(List<Phrase> out, String plain) {
        String t = plain.trim();
        if (!t.isEmpty()) out.add(new Phrase(t, 120, t));
    }
}
