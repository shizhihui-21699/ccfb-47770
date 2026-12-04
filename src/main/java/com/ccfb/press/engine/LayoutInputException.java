package com.ccfb.press.engine;

/**
 * 输入数据本身不满足求解前提时抛出(id 重复、面积超限等),与"某版数下无解"区分。
 */
public class LayoutInputException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LayoutInputException(String message) {
        super(message);
    }
}
