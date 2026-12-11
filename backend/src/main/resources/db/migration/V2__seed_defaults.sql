-- V2__seed_defaults.sql
-- Seed initial style templates and recharge packages

INSERT INTO style_templates (name, cover_image_url, style_prompt, sort_order, status) VALUES
('赛博霓虹', '/api/files/covers/cyber-neon.svg', 'Cyberpunk neon lighting, cyan and magenta reflections, futuristic urban glow, preserve original composition and subject geometry', 1, 'ENABLED'),
('吉卜力水彩', '/api/files/covers/ghibli-watercolor.svg', 'Hand-painted anime watercolor style, soft sunlight, warm pastel sky and gentle brush textures, preserve original layout', 2, 'ENABLED'),
('浮世绘版画', '/api/files/covers/ukiyo-e.svg', 'Traditional Japanese ukiyo-e woodblock print aesthetic, crisp ink outlines, mineral pigments, flat layered shading', 3, 'ENABLED'),
('复古胶片', '/api/files/covers/vintage-film.svg', '35mm Kodak Portra vintage film photography, warm halation, natural film grain, soft nostalgic contrast', 4, 'ENABLED'),
('二次元插画', '/api/files/covers/anime-illustration.svg', 'Clean modern Japanese anime digital illustration, crisp line art, vibrant cel shading, luminous highlights', 5, 'ENABLED');

INSERT INTO recharge_packages (name, price_cents, credits, status, sort_order) VALUES
('体验包', 990, 50, 'ENABLED', 1),
('创作包', 2990, 180, 'ENABLED', 2),
('灵感专业包', 6990, 500, 'ENABLED', 3);
