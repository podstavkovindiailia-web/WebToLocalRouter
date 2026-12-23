-- The article opens with a short label above the title and a row of key figures below it.
ALTER TABLE site
    ADD COLUMN tag   TEXT  NOT NULL DEFAULT '',
    ADD COLUMN stats JSONB NOT NULL DEFAULT '[]';

-- The scheme of links between words is now part of the text, and the picture beside the title is a ready-made one.
UPDATE site
SET cover = '/figures/cover.webp', cover_caption = 'Слои модели. Светятся активные участки'
WHERE cover = 'attention';

UPDATE site
SET body = replace(
        replace(body, '/figures/layers.svg', '/figures/layers.webp'),
        'Так устроена схема в начале статьи.',
        'Выберите слово на схеме, чтобы увидеть его связи.

![Схема связей между словами](/figures/attention "Модель связывает «она» с «кошкой», а не с «улицей». Чем толще пучок, тем сильнее связь. Значения условные.")');

UPDATE site
SET title = 'Как устроены *ИИ-модели*',
    tag   = 'Наука · Нейросети',
    stats = '[
      {"value": "175", "unit": "млрд", "label": "параметров у GPT-3, модели 2020 года"},
      {"value": "96", "unit": "слоёв", "label": "проходит каждый токен"},
      {"value": "12 288", "unit": "чисел", "label": "описывают один токен"},
      {"value": "300", "unit": "млрд", "label": "токенов прочитано при обучении"}
    ]'
WHERE title = 'Как устроены ИИ-модели';
