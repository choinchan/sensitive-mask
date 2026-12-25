package io.github.choinchan.sensitivemask;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 글 속의 주민등록번호·카드번호·휴대폰번호·계좌번호·메일 주소를 가린다.
 *
 * <p>정규식을 쓰지 않고 왼쪽에서 오른쪽으로 훑는 방식이라, 입력 길이에 비례하는 시간만 든다
 * (되짚기가 없다). 숫자 후보는 "숫자 묶음 사이에 '-' 또는 공백 하나"로 이어진 덩어리에서 찾고,
 * 규칙마다 모양·검증(날짜, 룬 검사 등)을 통과한 것만 가린다.
 *
 * <p>숫자는 두 번 훑는다. 먼저 모양이 분명한 번호를 모두 찾고, 나눔 표시가 빠지거나 섞인 휴대폰번호는
 * 그다음에 남은 자리에서만 찾는다. 그래서 느슨한 모양이 계좌·카드번호의 앞토막을 가로채지 못한다.
 */
public final class Masker {

    public enum Kind { RRN, CARD, PHONE, ACCOUNT, EMAIL }

    /** 앞에서 head 글자, 뒤에서 tail 글자를 남긴다. 숫자 규칙은 숫자만 세고 구분 기호는 그대로 둔다. */
    public record Keep(int head, int tail) {
        public Keep {
            if (head < 0 || tail < 0) {
                throw new IllegalArgumentException("head/tail must not be negative");
            }
        }
    }

    private static final int MAX_GROUPS = 6;

    private final Map<Kind, Keep> rules;
    private final char maskChar;

    private Masker(Map<Kind, Keep> rules, char maskChar) {
        this.rules = new EnumMap<>(rules);
        this.maskChar = maskChar;
    }

    /** 다섯 규칙 모두 켜고 기본 남김: 주민번호 앞 6, 카드 앞 4·뒤 4, 휴대폰 앞 3·뒤 4, 계좌 뒤 4, 메일 아이디 앞 1. */
    public static Masker defaults() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private final Map<Kind, Keep> rules = new EnumMap<>(Kind.class);
        private char maskChar = '*';

        private Builder() {
            rules.put(Kind.RRN, new Keep(6, 0));
            rules.put(Kind.CARD, new Keep(4, 4));
            rules.put(Kind.PHONE, new Keep(3, 4));
            rules.put(Kind.ACCOUNT, new Keep(0, 4));
            rules.put(Kind.EMAIL, new Keep(1, 0));
        }

        public Builder keep(Kind kind, int head, int tail) {
            rules.put(kind, new Keep(head, tail));
            return this;
        }

        public Builder disable(Kind kind) {
            rules.remove(kind);
            return this;
        }

        public Builder maskChar(char c) {
            this.maskChar = c;
            return this;
        }

        public Masker build() {
            return new Masker(rules, maskChar);
        }
    }

    public String mask(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = text;
        if (rules.containsKey(Kind.EMAIL)) {
            result = maskEmails(result);
        }
        return maskNumbers(result);
    }

    // ------------------------------------------------------------------ 메일

    private String maskEmails(String s) {
        int at = s.indexOf('@');
        if (at < 0) {
            return s;
        }
        Keep keep = rules.get(Kind.EMAIL);
        int n = s.length();
        StringBuilder out = null;
        int copied = 0;
        int from = 0;
        while (at >= 0) {
            int ls = at;
            while (ls > from && at - ls < 64 && isLocal(s.charAt(ls - 1))) {
                ls--;
            }
            int limit = Math.min(n, at + 1 + 255);
            int re = at + 1;
            while (re < limit && isDomain(s.charAt(re))) {
                re++;
            }
            while (re > at + 1 && (s.charAt(re - 1) == '.' || s.charAt(re - 1) == '-')) {
                re--;
            }
            if (ls < at && validDomain(s, at + 1, re)) {
                if (out == null) {
                    out = new StringBuilder(n);
                }
                out.append(s, copied, ls);
                appendMasked(out, s, ls, at, keep);
                copied = at;
                from = re;
                at = s.indexOf('@', re);
            } else {
                at = s.indexOf('@', at + 1);
            }
        }
        if (out == null) {
            return s;
        }
        return out.append(s, copied, n).toString();
    }

    private void appendMasked(StringBuilder out, String s, int start, int end, Keep keep) {
        int len = end - start;
        boolean all = keep.head() + keep.tail() >= len;
        for (int i = 0; i < len; i++) {
            boolean visible = !all && (i < keep.head() || i >= len - keep.tail());
            out.append(visible ? s.charAt(start + i) : maskChar);
        }
    }

    private static boolean validDomain(String s, int start, int end) {
        if (end - start < 4 || !isAlnum(s.charAt(start))) {
            return false;
        }
        int lastDot = -1;
        for (int i = start; i < end; i++) {
            char c = s.charAt(i);
            if (c == '.') {
                if (i + 1 < end && s.charAt(i + 1) == '.') {
                    return false;
                }
                lastDot = i;
            }
        }
        if (lastDot < 0 || end - lastDot - 1 < 2) {
            return false;
        }
        for (int i = lastDot + 1; i < end; i++) {
            if (!isAsciiLetter(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLocal(char c) {
        return isAlnum(c) || c == '.' || c == '_' || c == '%' || c == '+' || c == '-';
    }

    private static boolean isDomain(char c) {
        return isAlnum(c) || c == '.' || c == '-';
    }

    // ------------------------------------------------------------------ 숫자

    /** 가릴 자리 [start, end). skip 은 가리지 않고 건너뛸 앞 숫자 수(+82 의 82). */
    private record Hit(int start, int end, int skip, Keep keep) {
    }

    private String maskNumbers(String s) {
        List<Hit> hits = findNumbers(s);
        if (rules.containsKey(Kind.PHONE)) {
            hits = addLoosePhones(s, hits);
        }
        if (hits.isEmpty()) {
            return s;
        }
        StringBuilder out = new StringBuilder(s.length());
        int copied = 0;
        for (Hit h : hits) {
            out.append(s, copied, h.start());
            appendMaskedDigits(out, s, h.start(), h.end(), h.skip(), h.keep());
            copied = h.end();
        }
        return out.append(s, copied, s.length()).toString();
    }

    /** 모양이 분명한 번호를 왼쪽부터 차례로 찾는다. */
    private List<Hit> findNumbers(String s) {
        int n = s.length();
        List<Hit> hits = new ArrayList<>();
        int i = 0;
        int[] gs = new int[MAX_GROUPS];
        int[] ge = new int[MAX_GROUPS];
        char[] sep = new char[MAX_GROUPS];
        while (i < n) {
            if (!isDigit(s.charAt(i))) {
                i++;
                continue;
            }
            if (!leftBoundaryOk(s, i)) {
                i = runEnd(s, i);
                continue;
            }
            int k = 0;
            int p = i;
            boolean chainContinues = false;
            while (true) {
                int e = runEnd(s, p);
                gs[k] = p;
                ge[k] = e;
                k++;
                boolean more = e + 1 < n && (s.charAt(e) == '-' || s.charAt(e) == ' ') && isDigit(s.charAt(e + 1));
                if (!more) {
                    break;
                }
                if (k == MAX_GROUPS) {
                    chainContinues = true;
                    break;
                }
                sep[k] = s.charAt(e);
                p = e + 1;
            }

            boolean matched = false;
            // 덩어리가 6묶음에서 잘렸으면 첫 묶음에서 시작하는 것만 보고, 아래에서 한 묶음씩 밀어 다시 읽는다.
            int aEnd = chainContinues ? 1 : k;
            for (int a = 0; a < aEnd && !matched; a++) {
                for (int b = Math.min(k - 1, a + 4); b >= a; b--) {
                    if (!rightBoundaryOk(s, ge[b])) {
                        continue;
                    }
                    int[] skipAndKind = new int[2];
                    Keep keep = classify(s, gs, ge, sep, a, b, skipAndKind);
                    if (keep == null) {
                        continue;
                    }
                    hits.add(new Hit(gs[a], ge[b], skipAndKind[0], keep));
                    i = ge[b];
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                i = chainContinues ? gs[1] : ge[k - 1];
            }
        }
        return hits;
    }

    /**
     * 나눔 표시가 빠지거나 섞인 휴대폰번호(010-12345678, 010 1234-5678, +82 1012345678)를 더 찾는다.
     * 이미 찾은 자리(taken)와 조금이라도 겹치면 버린다. 011 302-1234-5678-91 의 011 302-1234 는 계좌번호의 앞토막이다.
     */
    private List<Hit> addLoosePhones(String s, List<Hit> taken) {
        int n = s.length();
        List<Hit> all = new ArrayList<>(taken.size());
        int next = 0;
        int i = 0;
        int[] gs = new int[4];
        int[] ge = new int[4];
        while (i < n) {
            if (next < taken.size() && i >= taken.get(next).start()) {
                all.add(taken.get(next));
                i = taken.get(next).end();
                next++;
                continue;
            }
            if (!isDigit(s.charAt(i))) {
                i++;
                continue;
            }
            Hit found = null;
            if (leftBoundaryOk(s, i)) {
                int limit = next < taken.size() ? taken.get(next).start() : n;
                int k = 0;
                int p = i;
                while (true) {
                    gs[k] = p;
                    ge[k] = runEnd(s, p);
                    p = ge[k] + 1;
                    k++;
                    if (k == gs.length || p >= limit || s.charAt(p - 1) != '-' && s.charAt(p - 1) != ' '
                            || !isDigit(s.charAt(p))) {
                        break;
                    }
                }
                for (int b = k - 1; b >= 0 && found == null; b--) {
                    if (rightBoundaryOk(s, ge[b])) {
                        found = loosePhone(s, gs, ge, b);
                    }
                }
            }
            if (found != null) {
                all.add(found);
                i = found.end();
            } else {
                i = runEnd(s, i);
            }
        }
        return all;
    }

    /** 묶음 0..b 가 느슨한 모양의 휴대폰번호면 그 자리를, 아니면 null. */
    private Hit loosePhone(String s, int[] gs, int[] ge, int b) {
        int total = 0;
        for (int g = 0; g <= b; g++) {
            total += ge[g] - gs[g];
        }
        if (total < 10 || total > 12) {
            return null;
        }
        char[] d = new char[total];
        int pos = 0;
        for (int g = 0; g <= b; g++) {
            for (int x = gs[g]; x < ge[g]; x++) {
                d[pos++] = s.charAt(x);
            }
        }
        Keep phone = rules.get(Kind.PHONE);
        if (gs[0] > 0 && s.charAt(gs[0] - 1) == '+') {
            boolean ok = d[0] == '8' && d[1] == '2' && isMobileRest(d, 2, total)
                    && ge[0] - gs[0] == 2 && b > 0 && phoneSplit(gs, ge, 1, b, 2);
            return ok ? new Hit(gs[0], ge[b], 2, new Keep(Math.max(0, phone.head() - 1), phone.tail())) : null;
        }
        boolean ok = total <= 11 && d[0] == '0' && isMobileRest(d, 1, total) && phoneSplit(gs, ge, 0, b, 3);
        return ok ? new Hit(gs[0], ge[b], 0, phone) : null;
    }

    /** 묶음 a..b 가 "앞자리(prefix) | 3~4 | 4"를 붙이거나 나눈 모양인지. 전체 자릿수는 부르는 쪽이 이미 확인했다. */
    private static boolean phoneSplit(int[] gs, int[] ge, int a, int b, int prefix) {
        int first = ge[a] - gs[a];
        int last = ge[b] - gs[b];
        return switch (b - a) {
            case 0 -> true;
            case 1 -> first == prefix || last == 4;
            case 2 -> first == prefix && last == 4;
            default -> false;
        };
    }

    private static boolean leftBoundaryOk(String s, int start) {
        return !(start > 0 && isWord(s.charAt(start - 1))
                || start > 1 && s.charAt(start - 1) == '.' && isDigit(s.charAt(start - 2)));
    }

    private static boolean rightBoundaryOk(String s, int end) {
        if (end >= s.length()) {
            return true;
        }
        char c = s.charAt(end);
        if (isWord(c)) {
            return false;
        }
        return !(c == '.' && end + 1 < s.length() && isDigit(s.charAt(end + 1)));
    }

    /** 규칙에 맞으면 그 규칙의 Keep 을, 아니면 null. skipAndKind[0] 은 가리지 않고 건너뛸 앞 숫자 수(+82 의 82). */
    private Keep classify(String s, int[] gs, int[] ge, char[] sep, int a, int b, int[] skipAndKind) {
        int c = b - a + 1;
        long total = 0;
        for (int g = a; g <= b; g++) {
            total += ge[g] - gs[g];
        }
        if (total < 9 || total > 19) {
            return null;
        }
        char[] d = new char[(int) total];
        int pos = 0;
        for (int g = a; g <= b; g++) {
            for (int x = gs[g]; x < ge[g]; x++) {
                d[pos++] = s.charAt(x);
            }
        }
        int t = d.length;

        if (rules.containsKey(Kind.PHONE)) {
            Keep phone = rules.get(Kind.PHONE);
            boolean plus = gs[a] > 0 && s.charAt(gs[a] - 1) == '+';
            if (plus && d[0] == '8' && d[1] == '2' && isMobileRest(d, 2, t) && intlShape(gs, ge, sep, a, b)) {
                skipAndKind[0] = 2;
                return new Keep(Math.max(0, phone.head() - 1), phone.tail());
            }
            if (!plus && (t == 10 || t == 11) && isMobileRest(d, 1, t) && d[0] == '0' && nationalShape(gs, ge, sep, a, b, t)) {
                return phone;
            }
        }
        if (rules.containsKey(Kind.RRN) && t == 13 && rrnShape(gs, ge, sep, a, b) && validRrnDate(d)) {
            return rules.get(Kind.RRN);
        }
        if (rules.containsKey(Kind.CARD) && t >= 13 && cardPrefix(d) && cardShape(gs, ge, sep, a, b) && luhn(d)) {
            return rules.get(Kind.CARD);
        }
        if (rules.containsKey(Kind.ACCOUNT) && t >= 10 && t <= 14 && c >= 3 && c <= 4
                && accountShape(gs, ge, sep, a, b)) {
            return rules.get(Kind.ACCOUNT);
        }
        return null;
    }

    /** d[from] 부터가 "1[016789]" + 숫자로 이어지는 휴대폰 뒷부분이고 전체 길이가 맞는지(0 포함 10·11자리 기준). */
    private static boolean isMobileRest(char[] d, int from, int t) {
        if (from == 1) {
            return d[1] == '1' && "016789".indexOf(d[2]) >= 0;
        }
        int rest = t - from;
        return (rest == 9 || rest == 10) && d[from] == '1' && "016789".indexOf(d[from + 1]) >= 0;
    }

    private static boolean nationalShape(int[] gs, int[] ge, char[] sep, int a, int b, int t) {
        int c = b - a + 1;
        if (c == 1) {
            return true;
        }
        if (c != 3 || sep[a + 1] != sep[a + 2]) {
            return false;
        }
        int l0 = ge[a] - gs[a];
        int l1 = ge[a + 1] - gs[a + 1];
        int l2 = ge[a + 2] - gs[a + 2];
        return l0 == 3 && l2 == 4 && (l1 == 3 || l1 == 4) && t == l0 + l1 + l2;
    }

    private static boolean intlShape(int[] gs, int[] ge, char[] sep, int a, int b) {
        int c = b - a + 1;
        if (c == 1) {
            return true;
        }
        // 82 | 10 | 1234 | 5678  또는  82 | 10 | 123 | 4567
        if (c != 4 || ge[a] - gs[a] != 2 || sep[a + 2] != sep[a + 3]) {
            return false;
        }
        int l1 = ge[a + 1] - gs[a + 1];
        int l2 = ge[a + 2] - gs[a + 2];
        int l3 = ge[a + 3] - gs[a + 3];
        return l1 == 2 && (l2 == 3 || l2 == 4) && l3 == 4;
    }

    private static boolean rrnShape(int[] gs, int[] ge, char[] sep, int a, int b) {
        int c = b - a + 1;
        if (c == 1) {
            return true;
        }
        return c == 2 && sep[a + 1] == '-' && ge[a] - gs[a] == 6 && ge[b] - gs[b] == 7;
    }

    /** 날짜 모양만 본다. 끝자리(검증 숫자)는 2020-10 이후 번호 체계에서 맞지 않을 수 있어 보지 않는다. */
    private static boolean validRrnDate(char[] d) {
        int g = d[6] - '0';
        if (g < 1 || g > 8) {
            return false;
        }
        int yy = (d[0] - '0') * 10 + (d[1] - '0');
        int mm = (d[2] - '0') * 10 + (d[3] - '0');
        int dd = (d[4] - '0') * 10 + (d[5] - '0');
        int century = (g == 1 || g == 2 || g == 5 || g == 6) ? 1900 : 2000;
        if (mm < 1 || mm > 12 || dd < 1) {
            return false;
        }
        return dd <= YearMonth.of(century + yy, mm).lengthOfMonth();
    }

    private static boolean cardPrefix(char[] d) {
        char c0 = d[0];
        char c1 = d[1];
        return c0 == '4' || c0 == '6' || c0 == '9'
                || (c0 == '5' && c1 >= '1' && c1 <= '5')
                || (c0 == '2' && c1 >= '2' && c1 <= '7')
                || (c0 == '3' && (c1 == '4' || c1 == '5' || c1 == '7'));
    }

    private static boolean cardShape(int[] gs, int[] ge, char[] sep, int a, int b) {
        int c = b - a + 1;
        if (c == 1) {
            return true;
        }
        for (int g = a + 2; g <= b; g++) {
            if (sep[g] != sep[a + 1]) {
                return false;
            }
        }
        if (c == 3 && ge[a] - gs[a] == 4 && ge[a + 1] - gs[a + 1] == 6 && ge[b] - gs[b] == 5) {
            return true; // 4-6-5 (아메리칸 익스프레스)
        }
        for (int g = a; g < b; g++) {
            if (ge[g] - gs[g] != 4) {
                return false;
            }
        }
        int last = ge[b] - gs[b];
        return last >= 1 && last <= 4;
    }

    private static boolean accountShape(int[] gs, int[] ge, char[] sep, int a, int b) {
        for (int g = a; g <= b; g++) {
            int len = ge[g] - gs[g];
            if (len < 2 || len > 8) {
                return false;
            }
            if (g > a && sep[g] != '-') {
                return false;
            }
        }
        // 2024-12-24-0001 처럼 날짜로 시작하는 번호는 계좌가 아니라고 본다.
        boolean dateLike = ge[a] - gs[a] == 4 && ge[a + 1] - gs[a + 1] == 2 && ge[a + 2] - gs[a + 2] == 2;
        return !dateLike;
    }

    private static boolean luhn(char[] d) {
        int sum = 0;
        boolean dbl = false;
        for (int i = d.length - 1; i >= 0; i--) {
            int v = d[i] - '0';
            if (dbl) {
                v *= 2;
                if (v > 9) {
                    v -= 9;
                }
            }
            sum += v;
            dbl = !dbl;
        }
        return sum % 10 == 0;
    }

    /** 숫자만 센다. skip 개의 앞 숫자는 그대로 두고, 나머지 N 개 중 앞 head·뒤 tail 만 남긴다. */
    private void appendMaskedDigits(StringBuilder out, String s, int start, int end, int skip, Keep keep) {
        int total = 0;
        for (int x = start; x < end; x++) {
            if (isDigit(s.charAt(x))) {
                total++;
            }
        }
        int n = total - skip;
        boolean all = keep.head() + keep.tail() >= n;
        int seen = 0;
        for (int x = start; x < end; x++) {
            char ch = s.charAt(x);
            if (!isDigit(ch)) {
                out.append(ch);
                continue;
            }
            int idx = seen++ - skip;
            boolean visible = idx < 0 || (!all && (idx < keep.head() || idx >= n - keep.tail()));
            out.append(visible ? ch : maskChar);
        }
    }

    // ------------------------------------------------------------------ 글자 도우미

    private static int runEnd(String s, int from) {
        int e = from;
        int n = s.length();
        while (e < n && isDigit(s.charAt(e))) {
            e++;
        }
        return e;
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isAsciiLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean isAlnum(char c) {
        return isAsciiLetter(c) || isDigit(c);
    }

    /** 숫자 바로 옆에 붙으면 다른 낱말의 일부로 보는 글자. 한글은 조사가 붙으므로 포함하지 않는다. */
    private static boolean isWord(char c) {
        return isAlnum(c) || c == '_';
    }
}
