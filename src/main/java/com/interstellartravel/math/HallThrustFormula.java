package com.interstellartravel.math;

import java.util.Locale;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;

/** 在读取配置时编译一次。只识别数值、两个输入和列出的数学函数。 */
public final class HallThrustFormula {
    public static final String DEFAULT_EXPRESSION = "thrustCoefficient * sqrt(RF)";
    public static final HallThrustFormula DEFAULT = new HallThrustFormula(
            DEFAULT_EXPRESSION, (rf, coefficient) -> coefficient * Math.sqrt(rf));

    private final String expression;
    private final DoubleBinaryOperator function;

    private HallThrustFormula(String expression, DoubleBinaryOperator function) {
        this.expression = expression;
        this.function = function;
    }

    public String expression() {
        return expression;
    }

    public static HallThrustFormula compile(String expression) {
        if (expression == null || expression.length() > 256) {
            throw new IllegalArgumentException("公式不能为空或超过 256 个字符");
        }
        Parser parser = new Parser(expression.trim());
        DoubleBinaryOperator result = parser.sum();
        if (parser.pos != parser.text.length()) throw parser.error("存在多余字符");
        return new HallThrustFormula(parser.text, result);
    }

    public double thrust(double coefficient, double rf) {
        if (rf <= 1 || !Double.isFinite(rf)) return 0;
        double value = function.applyAsDouble(rf, coefficient);
        return Double.isFinite(value) && value > 0 ? value : 0;
    }

    /** 自定义公式需随 RF 单调不减。返回达到目标所需的最少整数 RF，无法达到时返回正无穷。 */
    public double requiredRf(double coefficient, double target) {
        if (target <= 0) return 0;
        if (!Double.isFinite(target)) return Double.POSITIVE_INFINITY;
        long low = 1, high = 2;
        while (thrust(coefficient, high) < target) {
            if (high == Long.MAX_VALUE) return Double.POSITIVE_INFINITY;
            low = high;
            high = high > Long.MAX_VALUE / 2 ? Long.MAX_VALUE : high * 2;
        }
        while (high - low > 1) {
            long mid = low + (high - low) / 2;
            if (thrust(coefficient, mid) < target) low = mid;
            else high = mid;
        }
        return high;
    }

    private static final class Parser {
        private final String text;
        private int pos;
        private int depth;

        Parser(String text) { this.text = text; }

        IllegalArgumentException error(String reason) {
            return new IllegalArgumentException("第 " + (pos + 1) + " 个字符附近，" + reason);
        }

        private boolean take(char c) {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
            if (pos == text.length() || text.charAt(pos) != c) return false;
            pos++;
            return true;
        }

        private void expect(char c) {
            if (!take(c)) throw error("需要 " + c);
        }

        private static DoubleBinaryOperator combine(DoubleBinaryOperator a, DoubleBinaryOperator b,
                                                    DoubleBinaryOperator op) {
            return (rf, k) -> op.applyAsDouble(a.applyAsDouble(rf, k), b.applyAsDouble(rf, k));
        }

        DoubleBinaryOperator sum() {
            DoubleBinaryOperator value = product();
            while (true) {
                if (take('+')) value = combine(value, product(), (a, b) -> a + b);
                else if (take('-')) value = combine(value, product(), (a, b) -> a - b);
                else return value;
            }
        }

        private DoubleBinaryOperator product() {
            DoubleBinaryOperator value = unary();
            while (true) {
                if (take('*')) value = combine(value, unary(), (a, b) -> a * b);
                else if (take('/')) value = combine(value, unary(), (a, b) -> a / b);
                else return value;
            }
        }

        private DoubleBinaryOperator unary() {
            if (++depth > 32) throw error("嵌套超过 32 层");
            try {
                if (take('+')) return unary();
                if (take('-')) {
                    DoubleBinaryOperator inner = unary();
                    return (rf, k) -> -inner.applyAsDouble(rf, k);
                }
                DoubleBinaryOperator base = atom();
                return take('^') ? combine(base, unary(), Math::pow) : base;
            } finally {
                depth--;
            }
        }

        private DoubleBinaryOperator atom() {
            if (take('(')) {
                DoubleBinaryOperator value = sum();
                expect(')');
                return value;
            }
            int start = pos;
            if (pos == text.length() || !Character.isLetter(text.charAt(pos))) return number();
            while (pos < text.length() && Character.isLetterOrDigit(text.charAt(pos))) pos++;
            String name = text.substring(start, pos).toLowerCase(Locale.ROOT);
            if (name.equals("rf")) return (rf, k) -> rf;
            if (name.equals("thrustcoefficient")) return (rf, k) -> k;
            expect('(');
            DoubleBinaryOperator a = sum();
            if (take(',')) {
                DoubleBinaryOperator b = sum();
                expect(')');
                switch (name) {
                    case "min": return combine(a, b, Math::min);
                    case "max": return combine(a, b, Math::max);
                    case "pow": return combine(a, b, Math::pow);
                    default: throw error("未知双参数函数 " + name);
                }
            }
            expect(')');
            DoubleUnaryOperator op;
            switch (name) {
                case "sqrt": op = Math::sqrt; break;
                case "log10": op = Math::log10; break;
                case "ln": op = Math::log; break;
                case "abs": op = Math::abs; break;
                default: throw error("未知单参数函数 " + name);
            }
            return (rf, k) -> op.applyAsDouble(a.applyAsDouble(rf, k));
        }

        private DoubleBinaryOperator number() {
            int start = pos;
            digits();
            if (pos < text.length() && text.charAt(pos) == '.') {
                pos++;
                digits();
            }
            if (pos < text.length() && "eE".indexOf(text.charAt(pos)) >= 0) {
                pos++;
                if (pos < text.length() && "+-".indexOf(text.charAt(pos)) >= 0) pos++;
                digits();
            }
            try {
                double value = Double.parseDouble(text.substring(start, pos));
                if (!Double.isFinite(value)) throw error("数字超过范围");
                return (rf, k) -> value;
            } catch (NumberFormatException e) {
                throw error("需要数字、变量或函数");
            }
        }

        private void digits() {
            while (pos < text.length() && Character.isDigit(text.charAt(pos))) pos++;
        }
    }
}
