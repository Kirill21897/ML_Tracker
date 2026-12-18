package com.mltracker.app.web;

import org.springframework.stereotype.Component;
import org.thymeleaf.context.IExpressionContext;
import org.thymeleaf.dialect.AbstractDialect;
import org.thymeleaf.dialect.IExpressionObjectDialect;
import org.thymeleaf.expression.IExpressionObjectFactory;

import java.util.Set;

/**
 * Template utilities: {@code #mlt} (formatters) and {@code #icons} (inline SVG).
 * Expression objects instead of {@code @bean} references, because Thymeleaf
 * forbids bean references in restricted contexts such as th:utext.
 */
@Component
public class MltDialect extends AbstractDialect implements IExpressionObjectDialect {

    private final IExpressionObjectFactory factory;

    public MltDialect(Formats formats, IconRegistry icons) {
        super("ML Tracker");

        this.factory = new IExpressionObjectFactory() {

            @Override
            public Set<String> getAllExpressionObjectNames() {
                return Set.of("mlt", "icons");
            }

            @Override
            public Object buildObject(IExpressionContext context, String name) {
                return switch (name) {
                    case "mlt" -> formats;
                    case "icons" -> icons;
                    default -> null;
                };
            }

            @Override
            public boolean isCacheable(String name) {
                return true;
            }
        };
    }

    @Override
    public IExpressionObjectFactory getExpressionObjectFactory() {
        return factory;
    }
}
