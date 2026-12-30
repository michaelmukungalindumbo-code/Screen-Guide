# only.py <source folder> <test names…>: in a throwaway copy, keep only these of the ScreenGuide phone tests (TapThereTest always runs: it is TapThere's own)
import sys
root, keep = sys.argv[1], sys.argv[2:]; d = root + '/app/src/androidTest/java/zm/screenguide/'
for f in ('ScreensTest.kt', 'LiveGuideTest.kt'):
    s = open(d + f).read().replace('@Test ', '@org.junit.Ignore @Test ')
    for k in keep: s = s.replace('@org.junit.Ignore @Test fun ' + k + '(', '@Test fun ' + k + '(')
    open(d + f, 'w').write(s)
