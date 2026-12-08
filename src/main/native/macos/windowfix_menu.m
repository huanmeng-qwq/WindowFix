// WindowFix Cocoa menu diagnostics. Observes menus without altering their behavior.
#import <Cocoa/Cocoa.h>
#include <jni.h>
#include <pthread.h>

static NSObject *guard;
static NSMutableDictionary<NSValue *, NSNumber *> *starts;
static NSMutableArray<NSString *> *records;
static id beginObserver;
static id endObserver;
static BOOL enabled;
static NSTimer *frameTimer;
static JavaVM *javaVm;
static jclass macMessageFixClass;
static jmethodID runCocoaFrameMethod;

static void recordMenu(NSNotification *notification, BOOL begin)
{
    @autoreleasepool {
        @synchronized (guard) {
            if (!enabled) return;
            NSValue *key = [NSValue valueWithPointer:(__bridge const void *)notification.object];
            NSTimeInterval now = NSProcessInfo.processInfo.systemUptime;
            NSNumber *start = starts[key];
            if (begin) starts[key] = @(now);
            else [starts removeObjectForKey:key];
            NSString *duration = !begin && start
                ? [NSString stringWithFormat:@" durationMs=%.0f", (now - start.doubleValue) * 1000.0] : @"";
            NSString *record = [NSString stringWithFormat:@"%@ menu=%p uptime=%.3f mainThread=%@ nativeThread=%p activeMenus=%lu%@",
                begin ? @"begin" : @"end", (__bridge void *)notification.object, now,
                NSThread.isMainThread ? @"true" : @"false", (void *)pthread_self(),
                (unsigned long)starts.count, duration];
            // Bound diagnostics memory even if the Java worker stops consuming records.
            if (records.count >= 256) [records removeObjectAtIndex:0];
            [records addObject:record];
        }
    }
}

JNIEXPORT jboolean JNICALL Java_me_huanmeng_windowfix_MacMenuDiagnostics_installFrameTimerNative(JNIEnv *env, jclass cls)
{
    @autoreleasepool {
        if (!NSThread.isMainThread) return JNI_FALSE;
        if ((*env)->GetJavaVM(env, &javaVm) != JNI_OK) return JNI_FALSE;
        if (!macMessageFixClass) {
            jclass localClass = (*env)->FindClass(env, "me/huanmeng/windowfix/MacMessageFix");
            if (!localClass) return JNI_FALSE;
            macMessageFixClass = (*env)->NewGlobalRef(env, localClass);
            (*env)->DeleteLocalRef(env, localClass);
            if (!macMessageFixClass) return JNI_FALSE;
            runCocoaFrameMethod = (*env)->GetStaticMethodID(env, macMessageFixClass, "runCocoaFrame", "()V");
            if (!runCocoaFrameMethod) return JNI_FALSE;
        }
        if (!frameTimer) {
            frameTimer = [NSTimer timerWithTimeInterval:1.0 / 30.0 repeats:YES block:^(NSTimer *timer) {
                @autoreleasepool {
                    JNIEnv *callbackEnv = NULL;
                    if (!javaVm || (*javaVm)->GetEnv(javaVm, (void **)&callbackEnv, JNI_VERSION_1_8) != JNI_OK) return;
                    jclass callbackClass;
                    jmethodID callbackMethod;
                    @synchronized (guard) {
                        if (!enabled || !macMessageFixClass) return;
                        callbackClass = (*callbackEnv)->NewLocalRef(callbackEnv, macMessageFixClass);
                        callbackMethod = runCocoaFrameMethod;
                    }
                    if (callbackClass) {
                        // Never hold the native diagnostics lock while invoking Java/game code.
                        (*callbackEnv)->CallStaticVoidMethod(callbackEnv, callbackClass, callbackMethod);
                        (*callbackEnv)->DeleteLocalRef(callbackEnv, callbackClass);
                    }
                    if ((*callbackEnv)->ExceptionCheck(callbackEnv)) {
                        (*callbackEnv)->ExceptionDescribe(callbackEnv);
                        (*callbackEnv)->ExceptionClear(callbackEnv);
                        [timer invalidate];
                    }
                }
            }];
            NSRunLoop *loop = NSRunLoop.mainRunLoop;
            [loop addTimer:frameTimer forMode:NSRunLoopCommonModes];
            [loop addTimer:frameTimer forMode:NSEventTrackingRunLoopMode];
            [loop addTimer:frameTimer forMode:NSModalPanelRunLoopMode];
        }
        return frameTimer != nil ? JNI_TRUE : JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL Java_me_huanmeng_windowfix_MacMenuDiagnostics_installNative(JNIEnv *env, jclass cls)
{
    @autoreleasepool {
        if (!NSThread.isMainThread) return JNI_FALSE;
        if (!guard) guard = [NSObject new];
        @synchronized (guard) {
            if (enabled) return JNI_TRUE;
            starts = [NSMutableDictionary new];
            records = [NSMutableArray new];
            enabled = YES;
            NSNotificationCenter *center = NSNotificationCenter.defaultCenter;
            beginObserver = [center addObserverForName:NSMenuDidBeginTrackingNotification object:nil queue:nil
                usingBlock:^(NSNotification *note) { recordMenu(note, YES); }];
            endObserver = [center addObserverForName:NSMenuDidEndTrackingNotification object:nil queue:nil
                usingBlock:^(NSNotification *note) { recordMenu(note, NO); }];
        }
        return JNI_TRUE;
    }
}

JNIEXPORT jobjectArray JNICALL Java_me_huanmeng_windowfix_MacMenuDiagnostics_drainNative(JNIEnv *env, jclass cls)
{
    @autoreleasepool {
        @synchronized (guard) {
            NSTimeInterval now = NSProcessInfo.processInfo.systemUptime;
            double longest = 0;
            for (NSNumber *start in starts.allValues) longest = MAX(longest, now - start.doubleValue);
            NSString *state = [NSString stringWithFormat:@"activeMenus=%lu longestTrackingMs=%.0f",
                (unsigned long)starts.count, longest * 1000.0];
            NSMutableArray<NSString *> *snapshot = [NSMutableArray arrayWithObject:state];
            [snapshot addObjectsFromArray:records];
            [records removeAllObjects];
            jclass stringClass = (*env)->FindClass(env, "java/lang/String");
            if (!stringClass) return NULL;
            jobjectArray result = (*env)->NewObjectArray(env, (jsize)snapshot.count, stringClass, NULL);
            (*env)->DeleteLocalRef(env, stringClass);
            if (!result) return NULL;
            for (NSUInteger i = 0; i < snapshot.count; i++) {
                jstring text = (*env)->NewStringUTF(env, snapshot[i].UTF8String);
                if (!text) return NULL;
                (*env)->SetObjectArrayElement(env, result, (jsize)i, text);
                (*env)->DeleteLocalRef(env, text);
            }
            return result;
        }
    }
}

JNIEXPORT void JNICALL Java_me_huanmeng_windowfix_MacMenuDiagnostics_stopNative(JNIEnv *env, jclass cls)
{
    @autoreleasepool {
        id begin;
        id end;
        @synchronized (guard) {
            enabled = NO;
            if (frameTimer) {
                [frameTimer invalidate];
                frameTimer = nil;
            }
            begin = beginObserver;
            end = endObserver;
            beginObserver = nil;
            endObserver = nil;
            [starts removeAllObjects];
            [records removeAllObjects];
            if (macMessageFixClass) {
                (*env)->DeleteGlobalRef(env, macMessageFixClass);
                macMessageFixClass = NULL;
                runCocoaFrameMethod = NULL;
            }
        }
        // Remove outside the lock so an in-flight notification can finish.
        NSNotificationCenter *center = NSNotificationCenter.defaultCenter;
        if (begin) [center removeObserver:begin];
        if (end) [center removeObserver:end];
    }
}
