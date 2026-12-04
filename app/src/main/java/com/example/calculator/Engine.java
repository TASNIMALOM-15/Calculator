package com.example.calculator;

import java.math.BigDecimal;
import java.math.MathContext;

/** Pure-Java expression evaluator (no Android dependency, easy to unit-test). */
public final class Engine {
    private Engine() {}

    /** Evaluate and format. Throws on any invalid expression. */
    public static String eval(String expr, boolean degrees) {
        return fmt(new Parser(expr, degrees).parse());
    }

    /**
     * Live preview shown (small) before "=" is pressed.
     * Returns null when there is nothing useful to show.
     */
    public static String preview(String expr, boolean degrees) {
        String s = expr;
        // drop dangling operators so "5+3×" still previews 8
        while (s.length() > 0 && "+−-×÷^(".indexOf(s.charAt(s.length() - 1)) >= 0) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.isEmpty()) return null;
        // a plain number needs no preview
        if (s.matches("[−-]?[0-9.]+(E[−-]?[0-9]+)?")) return null;
        try {
            String r = eval(s, degrees);
            if (r.equals(s)) return null;
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    public static String fmt(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) throw new ArithmeticException();
        if (Math.abs(v) < 1e-14) v = 0;
        BigDecimal b = new BigDecimal(v).round(new MathContext(13)).stripTrailingZeros();
        String out;
        int exp = b.precision() - b.scale() - 1; // decimal exponent
        if (b.signum() != 0 && (exp >= 13 || exp < -9)) {
            out = b.round(new MathContext(10)).stripTrailingZeros().toString().replace("E+", "E");
        } else {
            out = b.toPlainString();
        }
        return out.replace('-', '−');
    }

    static final class Parser {
        private final String s;
        private int i = 0;
        private final boolean deg;

        Parser(String s, boolean deg) {
            this.s = s.replace('-', '−');
            this.deg = deg;
        }

        private char pk() { return i < s.length() ? s.charAt(i) : 0; }

        double parse() {
            double v = expr();
            if (i < s.length()) throw new RuntimeException("syntax");
            return v;
        }

        private double expr() {
            double v = term();
            while (pk() == '+' || pk() == '−') {
                char c = s.charAt(i++);
                double r = term();
                boolean pct = s.charAt(i - 1) == '%';
                if (pct) r = v * r;            // 50 + 10%  ->  50 + 5
                v = c == '+' ? v + r : v - r;
            }
            return v;
        }

        private double term() {
            double v = unary();
            for (;;) {
                char c = pk();
                if (c == '×' || c == '÷') {
                    i++;
                    double r = unary();
                    v = c == '×' ? v * r : v / r;
                } else if (startsOperand(c)) {
                    v *= unary();               // implicit multiplication: 2π, 3(4+1)
                } else break;
            }
            return v;
        }

        private boolean startsOperand(char c) {
            return Character.isDigit(c) || (c >= 'a' && c <= 'z') || c == '(' || c == 'π'
                    || c == '√' || c == '.';
        }

        private double unary() {
            if (pk() == '−') { i++; return -unary(); }
            if (pk() == '+') { i++; return unary(); }
            return pow();
        }

        private double pow() {
            double b = post();
            if (pk() == '^') { i++; return Math.pow(b, unary()); }
            return b;
        }

        private double post() {
            double v = prim();
            for (;;) {
                char c = pk();
                if (c == '!') { i++; v = fact(v); }
                else if (c == '%') { i++; v /= 100; }
                else if (c == '²') { i++; v *= v; }
                else break;
            }
            return v;
        }

        private static final String[] NAMES =
                {"asin", "acos", "atan", "sin", "cos", "tan", "log", "ln", "e"};

        private double prim() {
            char c = pk();
            if (c == '(') {
                i++;
                double v = expr();
                if (pk() == ')') i++;           // missing ")" is auto-closed
                return v;
            }
            if (c == 'π') { i++; return Math.PI; }
            if (c == '√') { i++; return Math.sqrt(prim()); }
            if (Character.isDigit(c) || c == '.') return number();
            for (String n : NAMES) {
                if (s.startsWith(n, i)) {
                    i += n.length();
                    if (n.equals("e")) return Math.E;
                    if (pk() != '(') throw new RuntimeException("syntax");
                    i++;
                    double a = expr();
                    if (pk() == ')') i++;
                    return fn(n, a);
                }
            }
            throw new RuntimeException("syntax");
        }

        private double number() {
            int st = i;
            while (Character.isDigit(pk()) || pk() == '.') i++;
            if (pk() == 'E') { // 1.5E20 produced by the formatter
                int save = i;
                i++;
                if (pk() == '−' || pk() == '+') i++;
                if (Character.isDigit(pk())) {
                    while (Character.isDigit(pk())) i++;
                } else i = save;
            }
            return Double.parseDouble(s.substring(st, i).replace('−', '-'));
        }

        private double fn(String n, double a) {
            double r = deg ? Math.toRadians(a) : a;
            switch (n) {
                case "sin": return Math.sin(r);
                case "cos": return Math.cos(r);
                case "tan": return Math.tan(r);
                case "asin": return deg ? Math.toDegrees(Math.asin(a)) : Math.asin(a);
                case "acos": return deg ? Math.toDegrees(Math.acos(a)) : Math.acos(a);
                case "atan": return deg ? Math.toDegrees(Math.atan(a)) : Math.atan(a);
                case "log": return Math.log10(a);
                case "ln": return Math.log(a);
                default: throw new RuntimeException("fn");
            }
        }

        private double fact(double v) {
            if (v < 0 || v != Math.floor(v) || v > 170) throw new ArithmeticException();
            double r = 1;
            for (int k = 2; k <= (int) v; k++) r *= k;
            return r;
        }
    }
}
