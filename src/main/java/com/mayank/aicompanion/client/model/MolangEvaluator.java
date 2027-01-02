package com.mayank.aicompanion.client.model;

import java.util.Locale;

/**
 * V3.1.0 Lightweight Fast Molang Expression Evaluator for Yes Steve Model (YSM) Animations.
 * Supports:
 * - Arithmetic (+ - * /), unary minus/plus, parentheses
 * - Comparisons (< <= > >= == !=), logical (&& || !), ternary (cond ? a : b), null-coalescing (a ?? b)
 * - Math functions: math.sin/cos/tan/abs/clamp/min/max/exp/floor/ceil/round/sqrt/pow/mod/lerp
 * - YSM & Bedrock queries: q.anim_time, q.life_time, q.ground_speed, q.vertical_speed,
 *   ysm.head_yaw, ysm.head_pitch, ysm.has_mainhand, ysm.has_offhand, ysm.second_order(name, target, ...),
 *   v.* variables (default 0.0, or null for ?? so expressions like v.roaming.red_bow_headdress??1 return 1!)
 */
public class MolangEvaluator {

    public static class Context {
        public float animTime;
        public float lifeTime;
        public float groundSpeed;
        public float verticalSpeed;
        public float headYaw;
        public float headPitch;
        public boolean hasMainHand;
        public boolean hasOffHand;
        public boolean onGround;
        public boolean isSneaking;
        public boolean isSprinting;
        public boolean isInWater;
    }

    public static float eval(String expr, Context ctx) {
        if (expr == null) return 0.0F;
        String s = expr.trim();
        if (s.isEmpty()) return 0.0F;
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException ignored) {
        }
        try {
            Parser p = new Parser(s, ctx);
            double res = p.parseExpression();
            if (Double.isNaN(res) || Double.isInfinite(res)) return 0.0F;
            return (float) res;
        } catch (Throwable ignored) {
            return 0.0F;
        }
    }

    private static class Parser {
        private final String s;
        private final int len;
        private final Context ctx;
        private int pos = 0;

        Parser(String s, Context ctx) {
            this.s = s;
            this.len = s.length();
            this.ctx = ctx;
        }

        private void skipWs() {
            while (pos < len && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        private boolean match(String tok) {
            skipWs();
            if (s.startsWith(tok, pos)) {
                pos += tok.length();
                return true;
            }
            return false;
        }

        private boolean peek(String tok) {
            skipWs();
            return s.startsWith(tok, pos);
        }

        double parseExpression() {
            double res = parseTernary();
            // Handle semicolon-separated statements (take last value or return)
            while (match(";")) {
                skipWs();
                if (pos >= len) break;
                res = parseTernary();
            }
            return res;
        }

        private double parseTernary() {
            double cond = parseNullCoalesce();
            if (match("?")) {
                double trueVal = parseTernary();
                double falseVal = 0.0;
                if (match(":")) {
                    falseVal = parseTernary();
                }
                return (Math.abs(cond) > 1e-6 && !Double.isNaN(cond)) ? trueVal : falseVal;
            }
            return cond;
        }

        private double parseNullCoalesce() {
            double left = parseOr();
            while (match("??")) {
                double right = parseOr();
                if (Double.isNaN(left)) {
                    left = right;
                }
            }
            return left;
        }

        private double parseOr() {
            double left = parseAnd();
            while (match("||")) {
                double right = parseAnd();
                left = (truthy(left) || truthy(right)) ? 1.0 : 0.0;
            }
            return left;
        }

        private double parseAnd() {
            double left = parseCompare();
            while (match("&&")) {
                double right = parseCompare();
                left = (truthy(left) && truthy(right)) ? 1.0 : 0.0;
            }
            return left;
        }

        private double parseCompare() {
            double left = parseAddSub();
            while (true) {
                if (match("<=")) {
                    left = safeNum(left) <= safeNum(parseAddSub()) ? 1.0 : 0.0;
                } else if (match(">=")) {
                    left = safeNum(left) >= safeNum(parseAddSub()) ? 1.0 : 0.0;
                } else if (match("==")) {
                    left = Math.abs(safeNum(left) - safeNum(parseAddSub())) < 1e-5 ? 1.0 : 0.0;
                } else if (match("!=")) {
                    left = Math.abs(safeNum(left) - safeNum(parseAddSub())) >= 1e-5 ? 1.0 : 0.0;
                } else if (match("<")) {
                    left = safeNum(left) < safeNum(parseAddSub()) ? 1.0 : 0.0;
                } else if (match(">")) {
                    left = safeNum(left) > safeNum(parseAddSub()) ? 1.0 : 0.0;
                } else {
                    break;
                }
            }
            return left;
        }

        private double parseAddSub() {
            double left = parseMulDiv();
            while (true) {
                if (match("+")) {
                    left = safeNum(left) + safeNum(parseMulDiv());
                } else if (match("-")) {
                    left = safeNum(left) - safeNum(parseMulDiv());
                } else {
                    break;
                }
            }
            return left;
        }

        private double parseMulDiv() {
            double left = parseUnary();
            while (true) {
                if (match("*")) {
                    left = safeNum(left) * safeNum(parseUnary());
                } else if (match("/")) {
                    double r = safeNum(parseUnary());
                    left = Math.abs(r) < 1e-7 ? 0.0 : (safeNum(left) / r);
                } else if (match("%")) {
                    double r = safeNum(parseUnary());
                    left = Math.abs(r) < 1e-7 ? 0.0 : (safeNum(left) % r);
                } else {
                    break;
                }
            }
            return left;
        }

        private double parseUnary() {
            if (match("-")) return -safeNum(parseUnary());
            if (match("+")) return safeNum(parseUnary());
            if (match("!")) return truthy(parseUnary()) ? 0.0 : 1.0;
            return parsePrimary();
        }

        private double parsePrimary() {
            skipWs();
            if (pos >= len) return 0.0;

            char ch = s.charAt(pos);
            if (ch == '(') {
                pos++;
                double val = parseTernary();
                match(")");
                return val;
            }
            if (ch == '\'' || ch == '"') {
                // Skip string literal (e.g. first argument to ysm.second_order('name', val, ...))
                char quote = ch;
                pos++;
                while (pos < len && s.charAt(pos) != quote) pos++;
                if (pos < len) pos++;
                return 0.0;
            }
            if (Character.isDigit(ch) || ch == '.') {
                int start = pos;
                while (pos < len && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
                try {
                    return Double.parseDouble(s.substring(start, pos));
                } catch (NumberFormatException ignored) {
                    return 0.0;
                }
            }

            // Identifier / function call (e.g. math.sin(...), ysm.head_yaw, q.ground_speed, v.roaming.a)
            int start = pos;
            while (pos < len) {
                char c = s.charAt(pos);
                if (Character.isLetterOrDigit(c) || c == '_' || c == '.' || c == ':') {
                    pos++;
                } else {
                    break;
                }
            }
            if (start == pos) {
                pos++;
                return 0.0;
            }

            String ident = s.substring(start, pos).toLowerCase(Locale.ROOT);
            // Ignore assignment statements like "v.x = ..." cleanly
            if (ident.equals("return")) {
                return parseTernary();
            }

            // Check if function call
            if (match("(")) {
                double[] args = new double[8];
                int argCount = 0;
                skipWs();
                if (!peek(")")) {
                    while (pos < len) {
                        double a = parseTernary();
                        if (argCount < args.length) args[argCount++] = safeNum(a);
                        if (!match(",")) break;
                    }
                }
                match(")");
                return evalFunction(ident, args, argCount);
            }

            // Variable / Query lookup
            return evalVariable(ident);
        }

        private double evalFunction(String fn, double[] a, int n) {
            return switch (fn) {
                case "math.sin" -> n >= 1 ? Math.sin(Math.toRadians(a[0])) : 0.0;
                case "math.cos" -> n >= 1 ? Math.cos(Math.toRadians(a[0])) : 0.0;
                case "math.tan" -> n >= 1 ? Math.tan(Math.toRadians(a[0])) : 0.0;
                case "math.abs" -> n >= 1 ? Math.abs(a[0]) : 0.0;
                case "math.exp" -> n >= 1 ? Math.exp(Math.max(-20.0, Math.min(20.0, a[0]))) : 1.0;
                case "math.sqrt" -> n >= 1 && a[0] > 0 ? Math.sqrt(a[0]) : 0.0;
                case "math.floor" -> n >= 1 ? Math.floor(a[0]) : 0.0;
                case "math.ceil" -> n >= 1 ? Math.ceil(a[0]) : 0.0;
                case "math.round" -> n >= 1 ? Math.round(a[0]) : 0.0;
                case "math.min" -> n >= 2 ? Math.min(a[0], a[1]) : (n == 1 ? a[0] : 0.0);
                case "math.max" -> n >= 2 ? Math.max(a[0], a[1]) : (n == 1 ? a[0] : 0.0);
                case "math.clamp" -> n >= 3 ? Math.max(a[1], Math.min(a[2], a[0])) : (n >= 1 ? a[0] : 0.0);
                case "math.pow" -> n >= 2 ? Math.pow(a[0], a[1]) : 0.0;
                case "math.mod" -> (n >= 2 && Math.abs(a[1]) > 1e-7) ? (a[0] % a[1]) : 0.0;
                case "math.lerp" -> n >= 3 ? (a[0] + (a[1] - a[0]) * a[2]) : (n >= 1 ? a[0] : 0.0);
                case "math.pi" -> Math.PI;
                // YSM spring/second-order damping helper: ysm.second_order('id', targetVal, freq, damp, init) -> return targetVal!
                case "ysm.second_order", "ysm.lerp" -> n >= 2 ? a[1] : 0.0;
                default -> 0.0;
            };
        }

        private double evalVariable(String id) {
            // If followed by "??" and it's a roaming/config variable, return NaN so "?? defaultVal" activates!
            if (id.startsWith("v.") || id.startsWith("variable.") || id.startsWith("t.") || id.startsWith("temp.")) {
                if (peek("??")) {
                    return Double.NaN;
                }
                if (id.endsWith("player_size") || id.endsWith("player_scale")) {
                    return 1.0;
                }
                return 0.0;
            }
            return switch (id) {
                case "true" -> 1.0;
                case "false" -> 0.0;
                case "q.anim_time", "query.anim_time" -> ctx.animTime;
                case "q.life_time", "query.life_time" -> ctx.lifeTime;
                case "q.ground_speed", "query.ground_speed", "q.modified_move_speed", "query.modified_move_speed" -> ctx.groundSpeed;
                case "q.vertical_speed", "query.vertical_speed" -> ctx.verticalSpeed;
                case "q.is_on_ground", "query.is_on_ground" -> ctx.onGround ? 1.0 : 0.0;
                case "q.is_sneaking", "query.is_sneaking" -> ctx.isSneaking ? 1.0 : 0.0;
                case "q.is_sprinting", "query.is_sprinting" -> ctx.isSprinting ? 1.0 : 0.0;
                case "q.is_in_water", "query.is_in_water" -> ctx.isInWater ? 1.0 : 0.0;
                case "ysm.head_yaw", "q.head_y_rotation", "query.head_y_rotation" -> ctx.headYaw;
                case "ysm.head_pitch", "q.head_x_rotation", "query.head_x_rotation" -> ctx.headPitch;
                case "ysm.has_mainhand" -> ctx.hasMainHand ? 1.0 : 0.0;
                case "ysm.has_offhand" -> ctx.hasOffHand ? 1.0 : 0.0;
                case "ysm.is_first_person", "ysm.is_close_eyes" -> 0.0;
                default -> 0.0;
            };
        }

        private boolean truthy(double v) {
            return !Double.isNaN(v) && Math.abs(v) > 1e-6;
        }

        private double safeNum(double v) {
            return Double.isNaN(v) ? 0.0 : v;
        }
    }
}
