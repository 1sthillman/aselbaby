"""Atel mascot prototype. Uses only primitives that exist 1:1 in android.graphics.Canvas,
so the numbers can be ported to Kotlin verbatim. Coordinate space: 100 x 100 units."""
import math, skia

def argb(h, a=255):
    h = h.lstrip('#'); return skia.Color(int(h[0:2],16), int(h[2:4],16), int(h[4:6],16), a)

INK='#2D2A5A'; BUTTER_TOP='#FFE680'; BUTTER='#FFC93C'; BUTTER_DEEP='#F0A500'
CREAM='#FFF8EA'; CHEEK='#FF8FB8'; MINT='#46D9A3'; ALERT='#FF4D6D'; SKY='#5CC8FF'

def paint(color=None, style=skia.Paint.kFill_Style, width=0, a=255, cap=skia.Paint.kRound_Cap):
    p = skia.Paint(AntiAlias=True, Style=style)
    if color: p.setColor(argb(color, a))
    if width: p.setStrokeWidth(width)
    p.setStrokeCap(cap); p.setStrokeJoin(skia.Paint.kRound_Join)
    return p

def vgrad(y0, y1, c0, c1):
    return skia.GradientShader.MakeLinear([(0,y0),(0,y1)], [argb(c0), argb(c1)])

def draw_mascot(cv, state, t=0.0, glow=None):
    """state: calm | happy | alert | lost | sleep"""
    bob = math.sin(t*2.0)*1.2 if state != 'alert' else math.sin(t*28)*1.4
    tilt = {'alert': math.sin(t*26)*2.2, 'lost': -4}.get(state, math.sin(t*1.3)*1.2)
    cv.save(); cv.translate(50, 52+bob); cv.rotate(tilt); cv.translate(-50, -52)

    # soft ground shadow (not rotated visually important)
    # antenna
    ant_sway = math.sin(t*2.6)*3 if state != 'lost' else -6
    ax, ay = 33, 20
    tipx, tipy = 27+ant_sway, 4
    cv.drawLine(ax, ay+4, tipx, tipy+3, paint(BUTTER_DEEP, skia.Paint.kStroke_Style, 3.6))
    bob_col = {'alert': ALERT, 'lost': '#B4AEDB', 'sleep': '#B4AEDB'}.get(state, MINT)
    cv.drawCircle(tipx, tipy, 5.4, paint(INK, a=40))
    cv.drawCircle(tipx, tipy-0.2, 5.0, paint(bob_col))
    cv.drawCircle(tipx-1.5, tipy-1.8, 1.4, paint('#FFFFFF', a=170))

    # side knobs (ears)
    for sx in (7.5, 92.5):
        r = skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(sx-4.2, 43, 8.4, 17), 4.2, 4.2)
        cv.drawRRect(r, paint(CHEEK))
        cv.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(sx-2.6, 45, 2.4, 9), 1.2, 1.2), paint('#FFFFFF', a=110))

    # body: lip (deep) then face with gradient
    body = skia.Rect.MakeXYWH(14, 20, 72, 74)
    cv.drawRRect(skia.RRect.MakeRectXY(body.makeOffset(0, 3.6), 27, 27), paint(BUTTER_DEEP))
    bp = paint(); bp.setShader(vgrad(20, 94, BUTTER_TOP, BUTTER))
    cv.drawRRect(skia.RRect.MakeRectXY(body, 27, 27), bp)
    # glossy highlight
    cv.drawOval(skia.Rect.MakeXYWH(19, 24, 20, 9), paint('#FFFFFF', a=120))

    # screen
    scr = skia.Rect.MakeXYWH(23, 29, 54, 44)
    cv.drawRRect(skia.RRect.MakeRectXY(scr.makeOffset(0, 1.6), 19, 19), paint('#E8C77B'))
    cv.drawRRect(skia.RRect.MakeRectXY(scr, 19, 19), paint(CREAM))

    # --- face ---
    blink = 0.12 if (t % 4.2) < 0.14 else 1.0
    ex = (38.5, 61.5); ey = 47
    def eye_open(cx, ry=5.6, rx=4.3):
        cv.drawOval(skia.Rect.MakeXYWH(cx-rx, ey-ry*blink, rx*2, ry*2*blink), paint(INK))
        if blink > .5:
            cv.drawCircle(cx+1.3, ey-2.2, 1.5, paint('#FFFFFF'))
    def arc_eye(cx, up=True):  # closed happy/sleepy eye
        p = skia.Path(); 
        if up: p.moveTo(cx-4.6, ey+1.5); p.quadTo(cx, ey-5.5, cx+4.6, ey+1.5)
        else:  p.moveTo(cx-4.6, ey-1.0); p.quadTo(cx, ey+5.0, cx+4.6, ey-1.0)
        cv.drawPath(p, paint(INK, skia.Paint.kStroke_Style, 2.4))

    if state == 'calm':
        for cx in ex: eye_open(cx)
        p = skia.Path(); p.moveTo(46, 58.5); p.quadTo(50, 62.3, 54, 58.5)
        cv.drawPath(p, paint(INK, skia.Paint.kStroke_Style, 2.2))
    elif state == 'happy':
        for cx in ex: arc_eye(cx, True)
        p = skia.Path(); p.moveTo(43.5, 56.5); p.quadTo(50, 57.5, 56.5, 56.5)
        p.quadTo(55.5, 65.5, 50, 65.5); p.quadTo(44.5, 65.5, 43.5, 56.5); p.close()
        cv.drawPath(p, paint(INK))
        cv.drawOval(skia.Rect.MakeXYWH(46.4, 61.2, 7.2, 4.3), paint('#FF7A93'))
    elif state == 'alert':
        for cx in ex:
            cv.drawOval(skia.Rect.MakeXYWH(cx-5.0, ey-6.8, 10, 13.6), paint(INK))
            cv.drawCircle(cx+1.4, ey-2.6, 1.9, paint('#FFFFFF'))
        # brows
        cv.drawLine(32.5, 37.5, 43.5, 40.5, paint(INK, skia.Paint.kStroke_Style, 2.6))
        cv.drawLine(67.5, 37.5, 56.5, 40.5, paint(INK, skia.Paint.kStroke_Style, 2.6))
        cv.drawOval(skia.Rect.MakeXYWH(46, 56.5, 8, 9.5), paint(INK))
        cv.drawOval(skia.Rect.MakeXYWH(47.7, 61.4, 4.6, 3.6), paint('#FF7A93'))
        # sweat drop
        d = skia.Path(); d.moveTo(80, 30); d.quadTo(84.5, 36.5, 82.2, 39.5); d.quadTo(79.5, 42, 77.2, 39.5); d.quadTo(75.5, 36.5, 80, 30); d.close()
        cv.drawPath(d, paint(SKY))
    elif state == 'lost':
        for cx in ex:
            cv.drawOval(skia.Rect.MakeXYWH(cx-4.3, ey-5.0, 8.6, 10.4), paint(INK))
            cv.drawCircle(cx+1.1, ey-1.8, 1.4, paint('#FFFFFF'))
        cv.drawLine(33, 38, 44, 36.5, paint(INK, skia.Paint.kStroke_Style, 2.3))
        cv.drawLine(67, 38, 56, 36.5, paint(INK, skia.Paint.kStroke_Style, 2.3))
        p = skia.Path(); p.moveTo(44.5, 62.5); p.quadTo(50, 57.2, 55.5, 62.5)
        cv.drawPath(p, paint(INK, skia.Paint.kStroke_Style, 2.2))
        # tear
        d = skia.Path(); d.moveTo(33.2, 53); d.quadTo(36, 57.5, 34.3, 59.5); d.quadTo(32.2, 61, 31, 59); d.quadTo(30.5, 56.5, 33.2, 53); d.close()
        cv.drawPath(d, paint(SKY))
    elif state == 'sleep':
        for cx in ex: arc_eye(cx, False)
        cv.drawOval(skia.Rect.MakeXYWH(47.4, 57.2, 5.2, 4.4), paint(INK, a=210))
    # cheeks
    ck = 0.95 if state != 'lost' else 0.55
    for cx in (31, 69):
        cv.drawOval(skia.Rect.MakeXYWH(cx-5.2, 57, 10.4, 6), paint(CHEEK, a=int(255*ck*0.85)))

    # speaker grille
    for i, gx in enumerate((37, 45, 53, 61)):
        pass
    for gx in (38, 46, 54):
        cv.drawRRect(skia.RRect.MakeRectXY(skia.Rect.MakeXYWH(gx, 80.0, 8.0, 4.0), 2, 2), paint(BUTTER_DEEP, a=170))

    cv.restore()

def draw_scene(path):
    W, H = 1500, 520
    surf = skia.Surface(W, H); cv = surf.getCanvas()
    sh = skia.GradientShader.MakeLinear([(0,0),(0,H)], [argb('#F3EFFF'), argb('#FFE9F3')])
    bg = skia.Paint(); bg.setShader(sh); cv.drawRect(skia.Rect.MakeWH(W,H), bg)
    states = ['calm','happy','alert','lost','sleep']
    labels = ['dinliyor','bağlı','ağlıyor!','koptu','uyuyor']
    fam = skia.Typeface.MakeFromFile('/home/claude/tools/fonts/dynapuff_bold.ttf')
    nun = skia.Typeface.MakeFromFile('/home/claude/tools/fonts/nunito_bold.ttf')
    for i, s in enumerate(states):
        cv.save(); cv.translate(i*300+30, 30); cv.scale(2.4, 2.4)
        draw_mascot(cv, s, t=1.9 + (0.0 if s!='alert' else 0.045))
        cv.restore()
        f = skia.Font(nun, 30); p = paint(INK)
        cv.drawString(labels[i], i*300+95, 330, f, p)
    f = skia.Font(fam, 92); cv.drawString("Atel", 40, 470, f, paint(INK))
    f2 = skia.Font(nun, 30); cv.drawString("Gece nöbetinde yanındayım — ğ ş ı İ ç ö ü ✓", 330, 460, f2, paint('#6A6797'))
    surf.makeImageSnapshot().save(path, skia.kPNG)

draw_scene('/home/claude/design/mascot_v1.png')
print('ok')
