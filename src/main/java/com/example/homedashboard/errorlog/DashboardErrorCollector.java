package com.example.homedashboard.errorlog;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.AppenderBase;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * Copies everything the backend logs as an error into the error log. Errors wait in a queue first,
 * because the most likely one is that the database itself is unreachable.
 */
@Component
class DashboardErrorCollector {

    private final BlockingQueue<ILoggingEvent> waiting = new ArrayBlockingQueue<>(200);
    private final ErrorLog errors;
    private final AppenderBase<ILoggingEvent> appender = new AppenderBase<>() {
        @Override
        protected void append(ILoggingEvent event) {
            if (event.getLevel().isGreaterOrEqual(Level.ERROR)) {
                waiting.offer(event); // when the queue is full the error is still in the container log
            }
        }
    };

    DashboardErrorCollector(ErrorLog errors) {
        this.errors = errors;
    }

    @PostConstruct
    void start() {
        appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        appender.start();
        rootLogger().addAppender(appender);
    }

    @PreDestroy
    void stop() {
        rootLogger().detachAppender(appender);
        appender.stop();
    }

    @Scheduled(fixedDelayString = "5s")
    void save() {
        for (ILoggingEvent event; (event = waiting.peek()) != null; waiting.remove(event)) {
            String detail = event.getLoggerName();
            if (event.getThrowableProxy() != null) {
                detail += "\n" + ThrowableProxyUtil.asString(event.getThrowableProxy());
            }
            try {
                errors.add(ErrorSource.DASHBOARD, title(event), detail, event.getInstant(), null);
            } catch (DataAccessException | TransactionException ex) {
                return; // the database is down; try again in 5 seconds
            }
        }
    }

    /** Adds the root cause. Failed requests all start with the same long Tomcat text, which is shortened. */
    private static String title(ILoggingEvent event) {
        String message = event.getFormattedMessage();
        if (message.startsWith("Servlet.service()")) {
            message = "A request failed";
        }
        IThrowableProxy cause = event.getThrowableProxy();
        if (cause == null) {
            return message;
        }
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        String type = cause.getClassName().substring(cause.getClassName().lastIndexOf('.') + 1);
        return message + ": " + type + (cause.getMessage() == null ? "" : " (" + cause.getMessage() + ")");
    }

    private static Logger rootLogger() {
        return (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    }
}
