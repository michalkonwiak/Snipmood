from snipmood_tools.feedsynth import generate_feed


def test_posts_are_deterministic_and_their_parts_sit_in_order() -> None:
    for seed in range(20):
        image, sample = generate_feed(seed, 1080, 2400)
        assert generate_feed(seed)[1] == sample
        left, top, right, bottom = sample.media
        assert (left, right) == (0, 1080) and 0 < top < bottom < 2400
        header = [line for line in sample.lines if line.text == sample.author]
        assert header and header[0].box[3] <= top
        caption_lines = [line for line in sample.lines if line.box[1] >= bottom and sample.author in line.text]
        assert caption_lines, "the caption starts with the author, as feeds print it"
        assert image.getpixel((540, (top + bottom) // 2)) != image.getpixel((540, 5))


def test_captions_never_contain_the_chrome_phrases() -> None:
    for seed in range(40):
        caption = generate_feed(seed)[1].caption
        assert "likes" not in caption and "komentarze" not in caption and "temu" not in caption
