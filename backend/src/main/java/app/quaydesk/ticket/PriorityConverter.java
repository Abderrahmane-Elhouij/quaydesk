package app.quaydesk.ticket;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class PriorityConverter implements AttributeConverter<Priority, Short> {

    @Override
    public Short convertToDatabaseColumn(Priority priority) {
        return priority == null ? null : (short) priority.level();
    }

    @Override
    public Priority convertToEntityAttribute(Short level) {
        return level == null ? null : Priority.ofLevel(level);
    }
}
